package com.example.thrivya.service;

import com.example.thrivya.dto.request.SkillProgressUpdateRequest;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SkillProgressService {

    private final UserRepository userRepository;
    private final SkillRepository skillRepository;
    private final CareerProfileRepository profileRepository;
    private final SkillProgressUpdateRepository progressRepository;
    private final SkillGapService skillGapService;
    private final SkillExtractionService skillExtractionService;
    private final ProfileSkillPersistenceService profileSkillPersistenceService;
    private final CareerClaimSyncService careerClaimSyncService;

    @Transactional
    public void updateProgress(
            String email,
            SkillProgressUpdateRequest request
    ) {
        if (request == null) {
            throw new IllegalArgumentException("Progress request is required");
        }

        String canonicalName =
                skillExtractionService.normalizeSkill(request.getSkillName());

        if (canonicalName == null) {
            throw new IllegalArgumentException("Skill name is required");
        }

        if (request.getUpdateText() == null
                || request.getUpdateText().isBlank()) {
            throw new IllegalArgumentException("Learning update is required");
        }

        double level = request.getReportedLevel() == null
                ? 0.5
                : request.getReportedLevel();

        if (!Double.isFinite(level) || level < 0.0 || level > 1.0) {
            throw new IllegalArgumentException(
                    "Reported level must be between 0 and 1"
            );
        }

        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Authenticated user not found"
                        )
                );

        CareerProfile profile = profileRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new IllegalArgumentException("Career profile not found")
                );

        String updateText = request.getUpdateText().trim();

        profileSkillPersistenceService.updateProgress(
                profile,
                canonicalName,
                level,
                updateText
        );

        Skill canonicalSkill =
                skillExtractionService.resolveCanonicalSkill(
                        canonicalName,
                        skillRepository
                );

        progressRepository.saveAndFlush(
                SkillProgressUpdate.builder()
                        .user(user)
                        .skill(canonicalSkill)
                        .updateText(updateText)
                        .reportedLevel(level)
                        .source("MANUAL_UPDATE")
                        .build()
        );

        careerClaimSyncService.syncFromProfile(email);
        if (profile.getSelectedRole() != null) {
            skillGapService.recalculateForCurrentRole(email);
        }
    }
}