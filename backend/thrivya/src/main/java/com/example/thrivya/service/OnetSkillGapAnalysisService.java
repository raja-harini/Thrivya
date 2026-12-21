package com.example.thrivya.service;

import com.example.thrivya.dto.response.OnetSkillGapAnalysisResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.CareerProfileRepository;
import com.example.thrivya.repository.ProfileSkillRepository;
import com.example.thrivya.repository.SkillGapAiAnalysisRepository;
import com.example.thrivya.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class OnetSkillGapAnalysisService {

    private final UserRepository userRepository;
    private final CareerProfileRepository careerProfileRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final RoleOnetMappingService roleOnetMappingService;
    private final AiServiceClient aiServiceClient;
    private final SkillGapAiAnalysisRepository analysisRepository;
    private final AiPredictionRecordService aiPredictionRecordService;

    /**
     * Runs O*NET catalogue coverage for the authenticated student's selected role,
     * then persists the complete, versioned Python response as an analysis snapshot.
     */
    public OnetSkillGapAnalysisResponse analyzeForCurrentStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Authenticated student account was not found."
                ));

        CareerProfile profile = careerProfileRepository
                .findByUserIdWithSelectedRole(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Career profile not found."
                ));

        Role role = profile.getSelectedRole();
        if (role == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Please select a career role before running O*NET skill-gap analysis."
            );
        }

        RoleOnetMapping mapping =
                roleOnetMappingService.resolveApprovedMapping(role.getTitle());

        List<ProfileSkill> profileSkills =
                profileSkillRepository.findAllByProfileIdWithSkill(profile.getId());
        List<String> skillNames = collectUniqueActiveSkillNames(profileSkills);

        if (skillNames.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Add at least one active skill to your career profile before running the analysis."
            );
        }

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("onet_soc_code", mapping.onetSocCode());
        request.put("skills", skillNames);

        final Map<String, Object> pythonResult;
        try {
            pythonResult = aiServiceClient.analyzeGaps(request);
        } catch (RestClientException exception) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The THRIVYA AI service could not complete the skill-gap analysis.",
                    exception
            );
        }

        validatePythonResult(pythonResult, mapping);

        Map<String, Object> occupation = asMap(pythonResult.get("occupation"));
        Map<String, Object> summary = asMap(pythonResult.get("summary"));

        String occupationTitle = stringValue(occupation.get("role_title"));
        String analysisMethod = stringValue(pythonResult.get("analysis_method"));
        String datasetVersion = stringValue(pythonResult.get("dataset_version"));
        Double coverage = numberValue(summary.get("overall_coverage_percent"));

        String predictionId = aiPredictionRecordService.record(
                user,
                "skill_gap_analysis",
                "onet_skill_gap_analyzer",
                datasetVersion + ":" + analysisMethod,
                "O*NET",
                "overall_coverage_percent=" + coverage,
                "skill-gap-analyzer|" + datasetVersion + "|" + analysisMethod
                        + "|" + mapping.onetSocCode(),
                "onetSocCode=" + mapping.onetSocCode()
                        + ";skills=" + skillNames.stream()
                        .map(String::trim)
                        .map(value -> value.toLowerCase(Locale.ROOT))
                        .sorted()
                        .collect(java.util.stream.Collectors.joining("|"))
        );

        SkillGapAiAnalysis saved = analysisRepository.save(
                SkillGapAiAnalysis.builder()
                        .predictionId(predictionId)
                        .profile(profile)
                        .role(role)
                        .onetSocCode(mapping.onetSocCode())
                        .occupationTitle(occupationTitle)
                        .datasetVersion(datasetVersion)
                        .analysisMethod(analysisMethod)
                        .overallCoveragePercent(coverage)
                        .analysisResult(pythonResult)
                        .build()
        );

        return toResponse(saved);
    }

    public OnetSkillGapAnalysisResponse getLatestForCurrentStudent(String email) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Authenticated student account was not found."
                ));

        CareerProfile profile = careerProfileRepository
                .findByUserIdWithSelectedRole(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Career profile not found."
                ));

        Role role = profile.getSelectedRole();
        if (role == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "No selected career role was found."
            );
        }

        SkillGapAiAnalysis latest = analysisRepository
                .findTopByProfileIdAndRoleIdOrderByCreatedAtDescIdDesc(
                        profile.getId(), role.getId()
                )
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "No O*NET skill-gap analysis has been saved for the selected role."
                ));

        return toResponse(latest);
    }

    private List<String> collectUniqueActiveSkillNames(List<ProfileSkill> profileSkills) {
        Map<String, String> unique = new LinkedHashMap<>();

        for (ProfileSkill profileSkill : profileSkills) {
            if (profileSkill == null || !profileSkill.isActive()
                    || profileSkill.getSkill() == null) {
                continue;
            }

            String canonicalName = profileSkill.getSkill().getCanonicalName();
            if (canonicalName == null || canonicalName.isBlank()) {
                continue;
            }

            String cleaned = canonicalName.trim();
            unique.putIfAbsent(cleaned.toLowerCase(Locale.ROOT), cleaned);
        }

        return new ArrayList<>(new LinkedHashSet<>(unique.values()));
    }

    private void validatePythonResult(
            Map<String, Object> result,
            RoleOnetMapping mapping
    ) {
        if (result == null) {
            throw invalidPythonResponse("The AI service returned an empty response.");
        }

        Map<String, Object> occupation = asMap(result.get("occupation"));
        Map<String, Object> summary = asMap(result.get("summary"));

        String returnedSocCode = stringValue(occupation.get("onet_soc_code"));
        String returnedDatasetVersion = stringValue(result.get("dataset_version"));
        String returnedMethod = stringValue(result.get("analysis_method"));
        Object coverage = summary.get("overall_coverage_percent");

        if (!mapping.onetSocCode().equals(returnedSocCode)) {
            throw invalidPythonResponse(
                    "The AI response occupation does not match the approved role mapping."
            );
        }

        if (!mapping.datasetVersion().equals(returnedDatasetVersion)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The approved role mapping uses dataset version "
                            + mapping.datasetVersion()
                            + " but the AI catalogue returned "
                            + returnedDatasetVersion
                            + ". Align the reference dataset versions before retrying."
            );
        }

        if (returnedMethod == null || returnedMethod.isBlank()
                || stringValue(occupation.get("role_title")) == null
                || !(coverage instanceof Number)) {
            throw invalidPythonResponse(
                    "The AI response is missing required occupation, method or coverage fields."
            );
        }

        if (!(result.get("matched_skills") instanceof List<?>)) {
            throw invalidPythonResponse("The AI response is missing matched_skills.");
        }
        if (!(result.get("not_observed_skills") instanceof List<?>)) {
            throw invalidPythonResponse("The AI response is missing not_observed_skills.");
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> asMap(Object value) {
        return value instanceof Map<?, ?> map
                ? (Map<String, Object>) map
                : Map.of();
    }

    private String stringValue(Object value) {
        return value instanceof String text ? text : null;
    }

    private Double numberValue(Object value) {
        return value instanceof Number number ? number.doubleValue() : null;
    }

    private ResponseStatusException invalidPythonResponse(String message) {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, message);
    }

    private OnetSkillGapAnalysisResponse toResponse(SkillGapAiAnalysis analysis) {
        return OnetSkillGapAnalysisResponse.builder()
                .analysisId(analysis.getId())
                .predictionId(analysis.getPredictionId())
                .profileId(analysis.getProfile().getId())
                .roleId(analysis.getRole().getId())
                .roleTitle(analysis.getRole().getTitle())
                .onetSocCode(analysis.getOnetSocCode())
                .occupationTitle(analysis.getOccupationTitle())
                .datasetVersion(analysis.getDatasetVersion())
                .analysisMethod(analysis.getAnalysisMethod())
                .overallCoveragePercent(analysis.getOverallCoveragePercent())
                .analysisResult(analysis.getAnalysisResult())
                .createdAt(analysis.getCreatedAt())
                .build();
    }
}
