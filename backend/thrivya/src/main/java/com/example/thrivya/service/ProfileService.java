
package com.example.thrivya.service;

import com.example.thrivya.dto.response.ProfileInputResponse;
import com.example.thrivya.dto.response.ResumeHistoryResponse;
import com.example.thrivya.dto.response.ResumeVersionResponse;
import com.example.thrivya.dto.response.SkillResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.multipart.MultipartFile;

import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileService {

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final ResumeRepository resumeRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final SkillExtractionService skillExtractionService;
    private final ResumeFileService resumeFileService;
    private final SkillGapService skillGapService;
    private final ProfileSkillPersistenceService profileSkillPersistenceService;
    private final CareerClaimSyncService careerClaimSyncService;

    // Consent and AI integration.
    private final ConsentService consentService;
    private final AiServiceClient aiServiceClient;
    private final AiPredictionRecordRepository aiPredictionRecordRepository;


    @Transactional
    public ProfileInputResponse saveManualSkills(
            String email,
            String skillsText
    ) {

        List<SkillExtractionService.ExtractedSkill> extractedSkills =
                skillExtractionService.extractFromManualText(skillsText);

        if (extractedSkills.isEmpty()) {
            throw new IllegalArgumentException(
                    "Enter at least one skill before saving"
            );
        }

        User user = getUser(email);

        CareerProfile profile =
                getOrCreateProfile(user, InputMode.MANUAL_SKILLS);

        profile.setInputMode(InputMode.MANUAL_SKILLS);
        profileRepository.saveAndFlush(profile);

        profileSkillPersistenceService.mergeManualSkills(
                profile,
                extractedSkills
        );

        // Keep career claims/provenance in sync immediately after manual input.
        careerClaimSyncService.syncFromProfile(email);
        recalculateSkillGapsIfRoleExists(email, profile);

        return buildProfileResponse(
                profile,
                getActiveResume(user.getId()),
                InputMode.MANUAL_SKILLS,
                "Skills added successfully. Existing skills were preserved."
        );
    }


    @Transactional
    public ProfileInputResponse saveResume(
            String email,
            MultipartFile file
    ) {

        User user = getUser(email);

        ResumeFileService.StoredResume storedResume =
                resumeFileService.saveAndExtract(file);

        try {

            if (storedResume.extractedText() == null
                    || storedResume.extractedText().isBlank()) {

                throw new IllegalArgumentException(
                        "No readable resume text was found. "
                                + "Upload a text-based PDF or DOCX. "
                                + "Scanned PDFs require OCR."
                );
            }

            /*
             * Extract and validate skills BEFORE changing the profile
             * input mode, deactivating the old resume, or activating
             * the new resume.
             */
            List<SkillExtractionService.ExtractedSkill> extractedSkills =
                    skillExtractionService.extractFromResumeText(
                            storedResume.extractedText()
                    );

            if (extractedSkills == null || extractedSkills.isEmpty()) {

                throw new IllegalArgumentException(
                        "Readable resume text was found, but no supported "
                                + "skills could be identified. Please check that "
                                + "your resume has a clear Skills/Technical Skills "
                                + "section, or add skills manually. Your existing "
                                + "active resume and profile were preserved."
                );
            }

            CareerProfile profile =
                    getOrCreateProfile(user, InputMode.RESUME_UPLOAD);

            int nextVersion = getNextResumeVersion(user.getId());

            Resume savedResume = resumeRepository.saveAndFlush(
                    Resume.builder()
                            .user(user)
                            .versionNumber(nextVersion)
                            .originalFileName(storedResume.originalFileName())
                            .storedFileName(storedResume.storedFileName())
                            .filePath(storedResume.filePath())
                            .contentType(storedResume.contentType())
                            .extractedText(storedResume.extractedText())
                            .active(false)
                            .build()
            );

            /*
             * Persist the new skill set first. If this fails,
             * the transaction rolls back and the old active resume remains.
             */
            profileSkillPersistenceService.refreshResumeSkills(
                    profile,
                    extractedSkills
            );

            profile.setInputMode(InputMode.RESUME_UPLOAD);
            profileRepository.saveAndFlush(profile);

            /*
             * Activate the new resume only after extraction and
             * profile-skill refresh have succeeded.
             */
            deactivateOldResumes(user.getId());

            savedResume.setActive(true);
            savedResume = resumeRepository.saveAndFlush(savedResume);

            // Sync only after the new resume is active.
            careerClaimSyncService.syncFromProfile(email);
            recalculateSkillGapsIfRoleExists(email, profile);

            ProfileInputResponse response = buildProfileResponse(
                    profile,
                    savedResume,
                    InputMode.RESUME_UPLOAD,
                    "Resume version "
                            + savedResume.getVersionNumber()
                            + " uploaded successfully. "
                            + extractedSkills.size()
                            + " resume skill(s) were detected. "
                            + "Resume-derived skills were refreshed while "
                            + "manual skills and learning-progress records "
                            + "were preserved."
            );

            /*
             * AI classification is optional.
             * Do not send extracted resume text to FastAPI
             * unless the user has granted consent for the active policy.
             */
            classifyResumeIfConsented(
                    user,
                    storedResume.extractedText(),
                    response
            );

            return response;

        } catch (RuntimeException exception) {

            /*
             * Database changes roll back because the exception escapes
             * this @Transactional method. Also remove the newly stored
             * file, which is outside the database transaction.
             */
            resumeFileService.deleteStoredResume(storedResume);

            throw exception;
        }
    }


    /**
     * Performs resume classification only when active consent exists.
     * AI service failures do not prevent a successful resume upload.
     */
    private void classifyResumeIfConsented(
            User user,
            String resumeText,
            ProfileInputResponse response
    ) {

        boolean consentGranted = consentService.hasActiveConsent(user.getEmail());

        if (!consentGranted) {

            response.setResumeClassificationStatus(
                    "SKIPPED_NO_CONSENT"
            );

            response.setResumeClassification(null);

            log.info(
                    "Resume classification skipped because active consent "
                            + "was not granted."
            );

            return;
        }

        try {

            Map<String, Object> request = new HashMap<>();
            request.put("resume_text", resumeText);

            Map<String, Object> classification =
                    aiServiceClient.classifyResume(request);

            if (classification == null) {

                response.setResumeClassificationStatus("UNAVAILABLE");

                response.setResumeClassification(null);

                return;
            }

            persistResumePrediction(user, classification);

            response.setResumeClassification(classification);
            response.setResumeClassificationStatus("COMPLETED");

            log.info("Resume category classification completed and version metadata recorded.");

        } catch (RestClientException exception) {

            /*
             * FastAPI may be unavailable, timeout, or return an error.
             * Do not fail the resume upload because classification is optional.
             */
            log.warn(
                    "Resume classification service is unavailable. "
                            + "Resume upload will remain successful. Reason: {}",
                    exception.getMessage()
            );

            response.setResumeClassificationStatus("UNAVAILABLE");

            response.setResumeClassification(null);
        }
    }


    /**
     * Stores prediction provenance without storing resume text or raw model input.
     * Only model identifiers, prediction label and SHA-256 fingerprints are retained.
     */
    private void persistResumePrediction(
            User user,
            Map<String, Object> classification
    ) {
        aiPredictionRecordRepository.save(
                AiPredictionRecord.builder()
                        .user(user)
                        .predictionId(requiredMetadata(classification, "prediction_id"))
                        .predictionType(requiredMetadata(classification, "task"))
                        .modelName(requiredMetadata(classification, "model"))
                        .modelVersion(requiredMetadata(classification, "model_version"))
                        .datasetName(String.valueOf(classification.getOrDefault("dataset", "unknown")))
                        .predictedLabel(requiredMetadata(classification, "predicted_category"))
                        .artifactSha256(requiredMetadata(classification, "artifact_sha256"))
                        .inputSha256(requiredMetadata(classification, "input_sha256"))
                        .build()
        );
    }

    private String requiredMetadata(Map<String, Object> classification, String key) {
        Object value = classification.get(key);
        if (value == null || value.toString().isBlank()) {
            throw new IllegalStateException(
                    "AI prediction response is missing required provenance field: " + key
            );
        }
        return value.toString();
    }

    @Transactional(readOnly = true)
    public ProfileInputResponse getCurrentProfile(String email) {

        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserIdWithSelectedRole(user.getId())
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Career profile not found"
                                )
                        );

        return buildProfileResponse(
                profile,
                getActiveResume(user.getId()),
                profile.getInputMode(),
                "Current profile loaded successfully"
        );
    }


    @Transactional(readOnly = true)
    public ResumeHistoryResponse getResumeHistory(String email) {

        User user = getUser(email);

        List<Resume> resumes =
                resumeRepository.findAllByUserIdOrderByVersionNumberDesc(
                        user.getId()
                );

        List<ResumeVersionResponse> versions = resumes.stream()
                .filter(Objects::nonNull)
                .map(resume ->
                        ResumeVersionResponse.builder()
                                .resumeId(resume.getId())
                                .versionNumber(resume.getVersionNumber())
                                .originalFileName(resume.getOriginalFileName())
                                .uploadedAt(resume.getUploadedAt())
                                .active(Boolean.TRUE.equals(resume.getActive()))
                                .build()
                )
                .toList();

        Resume activeResume = resumes.stream()
                .filter(Objects::nonNull)
                .filter(resume -> Boolean.TRUE.equals(resume.getActive()))
                .findFirst()
                .orElse(null);

        return ResumeHistoryResponse.builder()
                .activeResumeId(
                        activeResume == null ? null : activeResume.getId()
                )
                .activeVersionNumber(
                        activeResume == null
                                ? null
                                : activeResume.getVersionNumber()
                )
                .versions(versions)
                .build();
    }


    private ProfileInputResponse buildProfileResponse(
            CareerProfile profile,
            Resume resume,
            InputMode inputMode,
            String message
    ) {

        Long selectedRoleId = null;
        String selectedRoleTitle = null;

        if (profile.getSelectedRole() != null) {
            selectedRoleId = profile.getSelectedRole().getId();
            selectedRoleTitle = profile.getSelectedRole().getTitle();
        }

        return ProfileInputResponse.builder()
                .profileId(profile.getId())
                .resumeId(resume == null ? null : resume.getId())
                .inputMode(inputMode == null ? null : inputMode.name())
                .fileName(
                        resume == null ? null : resume.getOriginalFileName()
                )
                .extractedText(
                        resume == null ? null : resume.getExtractedText()
                )
                .desiredRole(profile.getDesiredRole())
                .selectedRoleId(selectedRoleId)
                .selectedRoleTitle(selectedRoleTitle)
                .skills(getSkillResponses(profile.getId()))
                .message(message)
                .build();
    }


    private void deactivateOldResumes(Long userId) {

        List<Resume> oldResumes =
                resumeRepository.findAllByUserIdOrderByVersionNumberDesc(
                        userId
                );

        oldResumes.forEach(resume -> resume.setActive(false));

        resumeRepository.saveAll(oldResumes);
        resumeRepository.flush();
    }


    private int getNextResumeVersion(Long userId) {

        int maximumVersion =
                resumeRepository.findAllByUserIdOrderByVersionNumberDesc(userId)
                        .stream()
                        .map(Resume::getVersionNumber)
                        .filter(Objects::nonNull)
                        .mapToInt(Integer::intValue)
                        .max()
                        .orElse(0);

        return Math.addExact(maximumVersion, 1);
    }


    private Resume getActiveResume(Long userId) {

        return resumeRepository
                .findFirstByUserIdAndActiveTrueOrderByVersionNumberDesc(userId)
                .orElse(null);
    }


    private void recalculateSkillGapsIfRoleExists(
            String email,
            CareerProfile profile
    ) {

        if (profile.getSelectedRole() != null) {
            skillGapService.recalculateForCurrentRole(email);
        }
    }


    /*
     * Source-specific ProfileSkill rows are provenance records,
     * not separate skill cards. Return one API skill per canonical Skill ID.
     */
    private List<SkillResponse> getSkillResponses(Long profileId) {

        Map<Long, List<ProfileSkill>> bySkill = profileSkillRepository
                .findAllByProfileIdWithSkill(profileId)
                .stream()
                .filter(Objects::nonNull)
                .filter(item ->
                        item.getSkill() != null
                                && item.getSkill().getId() != null
                )
                .collect(Collectors.groupingBy(
                        item -> item.getSkill().getId(),
                        LinkedHashMap::new,
                        Collectors.toList()
                ));

        return bySkill.values().stream()
                .map(this::toSkillResponse)
                .toList();
    }


    private SkillResponse toSkillResponse(List<ProfileSkill> items) {

        ProfileSkill first = items.get(0);

        String sources = items.stream()
                .map(ProfileSkill::getSource)
                .filter(Objects::nonNull)
                .flatMap(source -> Arrays.stream(source.split(",")))
                .map(String::trim)
                .filter(source -> !source.isBlank())
                .distinct()
                .collect(Collectors.joining(", "));

        Double confidence = items.stream()
                .filter(item ->
                        "RESUME_TEXT".equalsIgnoreCase(item.getSource())
                )
                .map(ProfileSkill::getConfidence)
                .filter(Objects::nonNull)
                .max(Double::compareTo)
                .orElse(null);

        String evidence = items.stream()
                .map(ProfileSkill::getEvidenceText)
                .filter(Objects::nonNull)
                .flatMap(text -> Arrays.stream(text.split("\\R")))
                .map(String::trim)
                .filter(line -> !line.isBlank())
                .distinct()
                .collect(Collectors.joining("\n"));

        return SkillResponse.builder()
                .name(first.getSkill().getCanonicalName())
                .source(sources)
                .confidence(confidence)
                .evidenceText(evidence.isBlank() ? null : evidence)
                .build();
    }


    private CareerProfile getOrCreateProfile(
            User user,
            InputMode inputMode
    ) {

        return profileRepository.findByUserId(user.getId())
                .orElseGet(() ->
                        profileRepository.saveAndFlush(
                                CareerProfile.builder()
                                        .user(user)
                                        .inputMode(inputMode)
                                        .build()
                        )
                );
    }


    private User getUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Authenticated user not found"
                        )
                );
    }
}
