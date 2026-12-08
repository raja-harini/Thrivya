
package com.example.thrivya.service;

import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class CareerClaimSyncService {

    private final EvidenceAccessService access;
    private final CareerProfileRepository profileRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final ResumeRepository resumeRepository;
    private final SkillProgressUpdateRepository progressRepository;
    private final StudentProjectRepository studentProjectRepository;
    private final StudentProjectSkillRepository studentProjectSkillRepository;
    private final ProjectEvidenceRepository projectEvidenceRepository;
    private final ProjectEvidenceSkillRepository projectEvidenceSkillRepository;
    private final SkillClaimRepository claimRepository;
    private final SkillClaimDeduplicationService deduplicationService;

    /**
     * Creates self-reported claims from data the student has saved.
     * Existing claims are skipped.
     *
     * @return number of newly created claims
     */
    @Transactional
    public int syncFromProfile(String email) {

        User student = access.requireActor(email, "STUDENT");

        CareerProfile profile = profileRepository
                .findByUserId(student.getId())
                .orElse(null);

        if (profile == null) {
            return 0;
        }

        int created = 0;

        Long activeResumeId = resumeRepository
                .findFirstByUserIdAndActiveTrueOrderByVersionNumberDesc(
                        student.getId()
                )
                .map(Resume::getId)
                .orElse(null);

        // 1. Skills saved in the career profile
        List<ProfileSkill> profileSkills =
                profileSkillRepository.findAllByProfileId(
                        profile.getId()
                );

        for (ProfileSkill profileSkill : profileSkills) {

            Skill skill = profileSkill.getSkill();
            String source = profileSkill.getSource();

            if (skill == null
                    || skill.getCanonicalName() == null) {
                continue;
            }

            String skillName = skill.getCanonicalName();

            if ("MANUAL_INPUT".equals(source)) {

                created += createIfMissing(
                        student,
                        skill,
                        "MANUAL_INPUT",
                        null,
                        "Student listed " + skillName
                                + " as a skill.",
                        sourceProof("MANUAL_INPUT", null, skillName,
                                profileSkill.getEvidenceText())
                );

            } else if ("RESUME_TEXT".equals(source)
                    && activeResumeId != null) {

                created += createIfMissing(
                        student,
                        skill,
                        "RESUME_TEXT",
                        activeResumeId,
                        "Resume mentions " + skillName + ".",
                        sourceProof("RESUME_TEXT", activeResumeId, skillName,
                                profileSkill.getEvidenceText())
                );
            }
        }

        // 2. Skills from saved learning progress
        List<SkillProgressUpdate> progressUpdates =
                progressRepository
                        .findAllByUserIdOrderByCreatedAtDesc(
                                student.getId()
                        );

        for (SkillProgressUpdate update : progressUpdates) {

            Skill skill = update.getSkill();

            if (skill == null || skill.getId() == null) {
                continue;
            }

            String skillName = skill.getCanonicalName();

            if (skillName == null || skillName.isBlank()) {
                continue;
            }

            String updateText = update.getUpdateText() == null
                    ? ""
                    : update.getUpdateText().trim();

            if (updateText.isBlank()) {
                updateText = "Student recorded learning progress.";
            }

            created += createIfMissing(
                    student,
                    skill,
                    "MANUAL_PROGRESS",
                    update.getId(),
                    "Student reported learning progress in "
                            + skillName + ": " + updateText,
                    sourceProof("MANUAL_PROGRESS", update.getId(), skillName,
                            updateText)
            );
        }

        // 3. Skills from projects with submitted evidence
        List<StudentProject> projects =
                studentProjectRepository
                        .findAllByUserIdOrderByCreatedAtDesc(
                                student.getId()
                        );

        for (StudentProject project : projects) {

            boolean hasEvidence =
                    (project.getEvidenceText() != null
                            && !project.getEvidenceText().isBlank())
                            || (project.getGithubUrl() != null
                            && !project.getGithubUrl().isBlank())
                            || (project.getLiveDemoUrl() != null
                            && !project.getLiveDemoUrl().isBlank());

            if (!hasEvidence) {
                continue;
            }

            List<StudentProjectSkill> projectSkills =
                    studentProjectSkillRepository
                            .findAllByStudentProjectId(
                                    project.getId()
                            );

            for (StudentProjectSkill projectSkill : projectSkills) {

                Skill skill = projectSkill.getSkill();

                if (skill == null
                        || skill.getCanonicalName() == null) {
                    continue;
                }

                created += createIfMissing(
                        student,
                        skill,
                        "STUDENT_PROJECT",
                        project.getId(),
                        "Student reports using "
                                + skill.getCanonicalName()
                                + " in the project \""
                                + project.getTitle()
                                + "\".",
                        sourceProof("STUDENT_PROJECT", project.getId(),
                                skill.getCanonicalName(),
                                project.getTitle() + " — "
                                        + safe(project.getStudentDescription()) + " — Evidence: "
                                        + safe(project.getEvidenceText()) + " — Repository: "
                                        + safe(project.getGithubUrl()) + " — Demo: "
                                        + safe(project.getLiveDemoUrl()))
                );
            }
        }

        // 4. Skills linked to the newer project-evidence module.
        // Project details and URLs remain student-provided until reviewed.
        List<ProjectEvidence> evidenceProjects =
                projectEvidenceRepository.findAllByUserIdOrderByCreatedAtDesc(
                        student.getId());

        for (ProjectEvidence project : evidenceProjects) {
            List<ProjectEvidenceSkill> linkedSkills =
                    projectEvidenceSkillRepository.findAllByProjectEvidenceId(
                            project.getId());

            for (ProjectEvidenceSkill linked : linkedSkills) {
                Skill skill = linked.getSkill();
                if (skill == null || skill.getId() == null
                        || skill.getCanonicalName() == null) {
                    continue;
                }

                String proof = project.getProjectName() + " — "
                        + project.getProjectDescription() + " — My contribution: "
                        + project.getStudentAction() + " — Result: "
                        + safe(project.getResultText()) + " — Repository: "
                        + safe(project.getGithubUrl()) + " — Demo: "
                        + safe(project.getLiveUrl());

                created += createIfMissing(
                        student,
                        skill,
                        "PROJECT_EVIDENCE",
                        project.getId(),
                        "Student reports using " + skill.getCanonicalName()
                                + " in project \"" + project.getProjectName()
                                + "\".",
                        sourceProof("PROJECT_EVIDENCE", project.getId(),
                                skill.getCanonicalName(), proof)
                );
            }
        }

        return created;
    }

    /** Create one claim per skill and append deduplicated source context. */
    private int createIfMissing(
            User student,
            Skill skill,
            String sourceType,
            Long sourceRecordId,
            String claimText,
            String sourceProof
    ) {

        if (skill == null || skill.getId() == null) {
            return 0;
        }

        // Consolidate any legacy duplicate active claims before syncing
        // another source into the canonical claim.
        SkillClaim current = deduplicationService.consolidateCurrent(
                student.getId(), skill.getId());

        if (current != null) {
            current.mergeSourceProvenance(sourceProof);
            current.mergeClaimText(claimText);
            current.refreshPrimarySource(sourceType, sourceRecordId);
            claimRepository.save(current);
            return 0;
        }

        SkillClaim saved = claimRepository.saveAndFlush(
                SkillClaim.builder()
                        .user(student)
                        .skill(skill)
                        .claimText(truncate(claimText, 500))
                        .sourceType(sourceType)
                        .sourceRecordId(sourceRecordId)
                        .sourceProvenance(sourceProof)
                        .build()
        );

        access.audit(
                student,
                "SKILL_CLAIM",
                saved.getId(),
                "CLAIM_CREATED",
                "Self-reported claim created from the student's "
                        + "saved profile data."
        );

        return 1;
    }

    private String sourceProof(
            String sourceType,
            Long sourceRecordId,
            String skillName,
            String evidence
    ) {
        String sourceKey = sourceType + "#"
                + (sourceRecordId == null ? "profile" : sourceRecordId)
                + " | " + skillName;
        String detail = evidence == null || evidence.isBlank()
                ? "Source record contains a skill mention."
                : evidence.trim().replaceAll("\\s+", " ");
        return sourceKey + " | " + truncate(detail, 1200);
    }

    private String safe(String value) {
        return value == null ? "" : value.trim();
    }

    private String truncate(String text, int max) {

        if (text == null || text.length() <= max) {
            return text;
        }

        return text.substring(0, max);
    }
}
