package com.example.thrivya.service;

import com.example.thrivya.dto.request.CreateProjectEvidenceRequest;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ProjectEvidenceService {

    private final UserRepository userRepository;
    private final SkillRepository skillRepository;
    private final ProjectEvidenceRepository projectEvidenceRepository;
    private final ProjectEvidenceSkillRepository projectEvidenceSkillRepository;
    private final SkillExtractionService skillExtractionService;
    private final CareerClaimSyncService careerClaimSyncService;

    @Transactional
    public ProjectEvidence createProject(
            String email,
            CreateProjectEvidenceRequest request
    ) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Authenticated user not found"
                        ));

        ProjectEvidence project =
                ProjectEvidence.builder()
                        .user(user)
                        .projectName(
                                request.getProjectName().trim()
                        )
                        .projectDescription(
                                request.getProjectDescription().trim()
                        )
                        .studentAction(
                                request.getStudentAction().trim()
                        )
                        .resultText(
                                cleanOptional(
                                        request.getResultText()
                                )
                        )
                        .githubUrl(
                                cleanOptional(
                                        request.getGithubUrl()
                                )
                        )
                        .liveUrl(
                                cleanOptional(
                                        request.getLiveUrl()
                                )
                        )
                        .verificationStatus(
                                "USER_CONFIRMED"
                        )
                        .build();

        ProjectEvidence savedProject =
                projectEvidenceRepository.save(project);

        if (request.getSkillNames() != null) {
            for (String skillName : request.getSkillNames()) {
                if (skillName == null
                        || skillName.isBlank()) {
                    continue;
                }

                // Resolve aliases through the same canonicalizer used by
                // resume and manual skill ingestion (e.g. JS/JavaScript).
                Skill skill = skillExtractionService.resolveCanonicalSkill(
                        skillName,
                        skillRepository
                );


                boolean alreadyLinked = projectEvidenceSkillRepository
                        .findAllByProjectEvidenceId(savedProject.getId())
                        .stream()
                        .anyMatch(link -> link.getSkill() != null
                                && link.getSkill().getId().equals(skill.getId()));
                if (alreadyLinked) {
                    continue;
                }

                projectEvidenceSkillRepository.save(
                        ProjectEvidenceSkill.builder()
                                .projectEvidence(
                                        savedProject
                                )
                                .skill(skill)
                                .build()
                );
            }
        }

        careerClaimSyncService.syncFromProfile(email);
        return savedProject;
    }

    private String cleanOptional(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}