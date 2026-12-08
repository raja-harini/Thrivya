package com.example.thrivya.service;

import com.example.thrivya.dto.request.CreateManualProjectRequest;
import com.example.thrivya.dto.request.SelectProjectRequest;
import com.example.thrivya.dto.request.UpdateProjectEvidenceRequest;
import com.example.thrivya.dto.response.ProjectSkillEvidenceResponse;
import com.example.thrivya.dto.response.StudentProjectResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StudentProjectService {

    private static final Set<ProjectStatus> STUDENT_ALLOWED_STATUSES =
            EnumSet.of(
                    ProjectStatus.IN_PROGRESS,
                    ProjectStatus.EVIDENCE_SUBMITTED,
                    ProjectStatus.COMPLETED
            );

    private static final int MAX_SKILLS = 15;

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final ProjectSuggestionRepository projectSuggestionRepository;
    private final StudentProjectRepository studentProjectRepository;
    private final StudentProjectSkillRepository studentProjectSkillRepository;
    private final SkillRepository skillRepository;
    private final SkillExtractionService skillExtractionService;
    private final CareerClaimSyncService careerClaimSyncService;

    // ------------------------------------------------------------------
    // Add a suggested project
    // ------------------------------------------------------------------

    @Transactional
    public StudentProjectResponse selectProject(
            String email,
            SelectProjectRequest request
    ) {
        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserId(user.getId())
                        .orElseThrow(() ->
                                notFound("Career profile not found"));

        ProjectSuggestion suggestion =
                projectSuggestionRepository
                        .findById(request.getSuggestionId())
                        .orElseThrow(() ->
                                notFound("Project suggestion not found"));

        if (Boolean.FALSE.equals(suggestion.getActive())) {
            throw conflict(
                    "This project suggestion is no longer available."
            );
        }

        if (studentProjectRepository
                .existsByUserIdAndProjectSuggestionId(
                        user.getId(),
                        suggestion.getId()
                )) {
            throw conflict(
                    "This suggested project is already in My Projects."
            );
        }

        assertTitleAvailable(user.getId(), suggestion.getTitle());

        StudentProject project =
                StudentProject.builder()
                        .user(user)
                        .projectSuggestion(suggestion)
                        .role(profile.getSelectedRole())
                        .sourceType(ProjectSourceType.SUGGESTED)
                        .title(suggestion.getTitle())
                        .normalizedTitle(
                                normalizeTitle(suggestion.getTitle())
                        )
                        .studentDescription(null)
                        .status(ProjectStatus.SELECTED)
                        .build();

        StudentProject saved = saveProject(project);

        List<Skill> skills =
                resolveSkills(
                        splitSuggestionSkills(
                                suggestion.getSkillsCovered()
                        )
                );

        List<StudentProjectSkill> rows =
                saveProjectSkills(saved, skills, "PLANNED");

        return toResponse(saved, rows);
    }

    // ------------------------------------------------------------------
    // Add a manual project
    // ------------------------------------------------------------------

    @Transactional
    public StudentProjectResponse createManualProject(
            String email,
            CreateManualProjectRequest request
    ) {
        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserId(user.getId())
                        .orElse(null);

        String title = clean(request.getTitle());
        String description = clean(request.getStudentDescription());
        String githubUrl = clean(request.getGithubUrl());
        String demoUrl = clean(request.getLiveDemoUrl());
        String evidenceText = clean(request.getEvidenceText());

        if (title == null) {
            throw badRequest("Project title is required.");
        }

        if (description == null) {
            throw badRequest("Project description is required.");
        }

        ProjectStatus status =
                request.getStatus() == null
                        ? ProjectStatus.IN_PROGRESS
                        : request.getStatus();

        validateStudentStatus(status);
        validateEvidenceForStatus(
                status,
                githubUrl,
                demoUrl,
                evidenceText
        );

        List<String> skillNames =
                normalizeManualSkillNames(request.getSkills());

        if (skillNames.isEmpty()) {
            throw badRequest(
                    "Add at least one skill used in this project."
            );
        }

        assertTitleAvailable(user.getId(), title);
        assertGithubAvailable(user.getId(), githubUrl, null);

        StudentProject project =
                StudentProject.builder()
                        .user(user)
                        .role(
                                profile == null
                                        ? null
                                        : profile.getSelectedRole()
                        )
                        .sourceType(ProjectSourceType.MANUAL)
                        .title(title)
                        .normalizedTitle(normalizeTitle(title))
                        .studentDescription(description)
                        .githubUrl(githubUrl)
                        .liveDemoUrl(demoUrl)
                        .evidenceText(evidenceText)
                        .status(status)
                        .completedAt(
                                status == ProjectStatus.COMPLETED
                                        ? LocalDateTime.now()
                                        : null
                        )
                        .build();

        StudentProject saved = saveProject(project);

        String skillEvidenceStatus =
                hasEvidence(githubUrl, demoUrl, evidenceText)
                        ? "SUBMITTED"
                        : "SELF_REPORTED";

        List<StudentProjectSkill> rows =
                saveProjectSkills(
                        saved,
                        resolveSkills(skillNames),
                        skillEvidenceStatus
                );

        careerClaimSyncService.syncFromProfile(email);
        return toResponse(saved, rows);
    }

    // ------------------------------------------------------------------
    // Update evidence
    // ------------------------------------------------------------------

    @Transactional
    public StudentProjectResponse updateEvidence(
            String email,
            Long projectId,
            UpdateProjectEvidenceRequest request
    ) {
        User user = getUser(email);

        StudentProject project =
                studentProjectRepository
                        .findByIdAndUserId(projectId, user.getId())
                        .orElseThrow(() ->
                                notFound("Project not found"));

        if (project.getStatus() == ProjectStatus.VERIFIED) {
            throw conflict(
                    "A reviewed project cannot be edited. Contact your reviewer."
            );
        }

        ProjectStatus requested = request.getStatus();

        if (requested == ProjectStatus.VERIFIED) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only an authorized reviewer can mark a project as verified."
            );
        }

        if (requested != null) {
            validateStudentStatus(requested);
        }

        String description = clean(request.getStudentDescription());
        String githubUrl = clean(request.getGithubUrl());
        String demoUrl = clean(request.getLiveDemoUrl());
        String evidenceText = clean(request.getEvidenceText());

        if (description == null) {
            throw badRequest("Project description is required.");
        }

        ProjectStatus finalStatus =
                requested == null ? project.getStatus() : requested;

        validateEvidenceForStatus(
                finalStatus,
                githubUrl,
                demoUrl,
                evidenceText
        );

        assertGithubAvailable(
                user.getId(),
                githubUrl,
                project.getId()
        );

        project.setStudentDescription(description);
        project.setGithubUrl(githubUrl);
        project.setLiveDemoUrl(demoUrl);
        project.setEvidenceText(evidenceText);
        project.setStatus(finalStatus);

        if (project.getStartedAt() == null
                && finalStatus != ProjectStatus.SELECTED
                && finalStatus != ProjectStatus.SUGGESTED) {
            project.setStartedAt(LocalDateTime.now());
        }

        if (finalStatus == ProjectStatus.COMPLETED) {
            if (project.getCompletedAt() == null) {
                project.setCompletedAt(LocalDateTime.now());
            }
        } else {
            project.setCompletedAt(null);
        }

        StudentProject saved = studentProjectRepository.save(project);

        List<StudentProjectSkill> rows =
                studentProjectSkillRepository
                        .findAllByStudentProjectId(saved.getId());

        // Evidence was submitted by the student. It is not reviewed.
        if (hasEvidence(githubUrl, demoUrl, evidenceText)) {
            rows.forEach(row -> row.setEvidenceStatus("SUBMITTED"));
            studentProjectSkillRepository.saveAll(rows);
        }

        careerClaimSyncService.syncFromProfile(email);
        return toResponse(saved, rows);
    }

    // ------------------------------------------------------------------
    // List projects
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<StudentProjectResponse> getMyProjects(String email) {
        User user = getUser(email);

        List<StudentProject> projects =
                studentProjectRepository
                        .findAllByUserIdOrderByCreatedAtDesc(
                                user.getId()
                        );

        if (projects.isEmpty()) {
            return List.of();
        }

        List<Long> projectIds =
                projects.stream()
                        .map(StudentProject::getId)
                        .toList();

        Map<Long, List<StudentProjectSkill>> rowsByProject =
                studentProjectSkillRepository
                        .findAllByStudentProjectIdIn(projectIds)
                        .stream()
                        .collect(
                                Collectors.groupingBy(row ->
                                        row.getStudentProject().getId()
                                )
                        );

        return projects.stream()
                .map(project ->
                        toResponse(
                                project,
                                rowsByProject.getOrDefault(
                                        project.getId(),
                                        List.of()
                                )
                        )
                )
                .toList();
    }

    // ------------------------------------------------------------------
    // Duplicate and validation helpers
    // ------------------------------------------------------------------

    /**
     * Compares in memory so that older rows without a stored
     * normalized title are still detected.
     */
    private void assertTitleAvailable(Long userId, String title) {
        String normalized = normalizeTitle(title);

        boolean duplicate =
                studentProjectRepository
                        .findAllByUserIdOrderByCreatedAtDesc(userId)
                        .stream()
                        .anyMatch(existing ->
                                normalized.equals(
                                        normalizeTitle(existing.getTitle())
                                )
                        );

        if (duplicate) {
            throw conflict(
                    "A project with this title is already in My Projects."
            );
        }
    }

    private void assertGithubAvailable(
            Long userId,
            String githubUrl,
            Long excludeProjectId
    ) {
        String normalized = normalizeUrl(githubUrl);

        if (normalized == null) {
            return;
        }

        boolean duplicate =
                studentProjectRepository
                        .findAllByUserIdOrderByCreatedAtDesc(userId)
                        .stream()
                        .filter(existing ->
                                excludeProjectId == null
                                        || !existing.getId()
                                        .equals(excludeProjectId)
                        )
                        .anyMatch(existing ->
                                normalized.equals(
                                        normalizeUrl(existing.getGithubUrl())
                                )
                        );

        if (duplicate) {
            throw conflict(
                    "This repository URL is already used by another project in My Projects."
            );
        }
    }

    private void validateStudentStatus(ProjectStatus status) {
        if (!STUDENT_ALLOWED_STATUSES.contains(status)) {
            throw badRequest(
                    "Status must be IN_PROGRESS, EVIDENCE_SUBMITTED, or COMPLETED."
            );
        }
    }

    private void validateEvidenceForStatus(
            ProjectStatus status,
            String githubUrl,
            String demoUrl,
            String evidenceText
    ) {
        boolean needsEvidence =
                status == ProjectStatus.EVIDENCE_SUBMITTED
                        || status == ProjectStatus.COMPLETED;

        if (needsEvidence
                && !hasEvidence(githubUrl, demoUrl, evidenceText)) {
            throw badRequest(
                    "Add a repository URL, a demo URL, or evidence details before marking this project as evidence submitted or completed."
            );
        }
    }

    private boolean hasEvidence(
            String githubUrl,
            String demoUrl,
            String evidenceText
    ) {
        return githubUrl != null
                || demoUrl != null
                || evidenceText != null;
    }

    private StudentProject saveProject(StudentProject project) {
        try {
            return studentProjectRepository.saveAndFlush(project);
        } catch (DataIntegrityViolationException exception) {
            // Thrown by the unique index if two requests race.
            throw conflict("This project is already in My Projects.");
        }
    }

    // ------------------------------------------------------------------
    // Skill helpers
    // ------------------------------------------------------------------

    private List<String> splitSuggestionSkills(String skillsCovered) {
        if (skillsCovered == null || skillsCovered.isBlank()) {
            return List.of();
        }

        return dedupeIgnoreCase(
                Arrays.stream(skillsCovered.split("[,\\r\\n]+"))
                        .map(String::trim)
                        .filter(value -> !value.isBlank())
                        .toList()
        );
    }

    private List<String> normalizeManualSkillNames(
            List<String> enteredSkills
    ) {
        if (enteredSkills == null || enteredSkills.isEmpty()) {
            return List.of();
        }

        List<String> cleaned =
                enteredSkills.stream()
                        .map(this::clean)
                        .filter(value -> value != null)
                        .map(value -> value.replaceAll("\\s+", " "))
                        .toList();

        List<String> unique = dedupeIgnoreCase(cleaned);

        if (unique.size() > MAX_SKILLS) {
            throw badRequest(
                    "Add at most " + MAX_SKILLS + " skills."
            );
        }

        // Reuse the same alias normalization used for profile skills.
        List<String> canonical =
                skillExtractionService
                        .extractFromManualText(String.join(",", unique))
                        .stream()
                        .map(SkillExtractionService.ExtractedSkill::name)
                        .toList();

        return dedupeIgnoreCase(canonical);
    }

    private List<String> dedupeIgnoreCase(List<String> values) {
        Map<String, String> unique = new LinkedHashMap<>();

        for (String value : values) {
            unique.putIfAbsent(
                    value.toLowerCase(Locale.ROOT),
                    value
            );
        }

        return new ArrayList<>(unique.values());
    }

    private List<Skill> resolveSkills(List<String> skillNames) {
        return skillNames.stream()
                .map(skillName ->
                        skillRepository
                                .findByCanonicalNameIgnoreCase(skillName)
                                .orElseGet(() ->
                                        skillRepository.save(
                                                Skill.builder()
                                                        .canonicalName(
                                                                skillName
                                                        )
                                                        .build()
                                        )
                                )
                )
                .toList();
    }

    private List<StudentProjectSkill> saveProjectSkills(
            StudentProject project,
            List<Skill> skills,
            String evidenceStatus
    ) {
        List<StudentProjectSkill> rows =
                skills.stream()
                        .map(skill ->
                                StudentProjectSkill.builder()
                                        .studentProject(project)
                                        .skill(skill)
                                        .evidenceStatus(evidenceStatus)
                                        .build()
                        )
                        .toList();

        return studentProjectSkillRepository.saveAll(rows);
    }

    // ------------------------------------------------------------------
    // Mapping and normalization
    // ------------------------------------------------------------------

    private StudentProjectResponse toResponse(
            StudentProject project,
            List<StudentProjectSkill> rows
    ) {
        List<StudentProjectSkill> sortedRows =
                rows.stream()
                        .sorted(
                                Comparator.comparing(
                                        row -> row.getSkill()
                                                .getCanonicalName(),
                                        String.CASE_INSENSITIVE_ORDER
                                )
                        )
                        .toList();

        List<ProjectSkillEvidenceResponse> skillEvidence =
                sortedRows.stream()
                        .map(row ->
                                ProjectSkillEvidenceResponse.builder()
                                        .skillName(
                                                row.getSkill()
                                                        .getCanonicalName()
                                        )
                                        .evidenceStatus(
                                                row.getEvidenceStatus()
                                        )
                                        .build()
                        )
                        .toList();

        String sourceType =
                project.getSourceType() != null
                        ? project.getSourceType().name()
                        : (project.getProjectSuggestion() != null
                        ? ProjectSourceType.SUGGESTED.name()
                        : ProjectSourceType.MANUAL.name());

        return StudentProjectResponse.builder()
                .studentProjectId(project.getId())
                .projectSuggestionId(
                        project.getProjectSuggestion() == null
                                ? null
                                : project.getProjectSuggestion().getId()
                )
                .sourceType(sourceType)
                .title(project.getTitle())
                .roleTitle(
                        project.getRole() == null
                                ? null
                                : project.getRole().getTitle()
                )
                .status(project.getStatus().name())
                .studentDescription(project.getStudentDescription())
                .githubUrl(project.getGithubUrl())
                .liveDemoUrl(project.getLiveDemoUrl())
                .evidenceText(project.getEvidenceText())
                .skills(
                        skillEvidence.stream()
                                .map(
                                        ProjectSkillEvidenceResponse::getSkillName
                                )
                                .toList()
                )
                .skillEvidence(skillEvidence)
                .startedAt(project.getStartedAt())
                .completedAt(project.getCompletedAt())
                .createdAt(project.getCreatedAt())
                .build();
    }

    private String normalizeTitle(String value) {
        if (value == null) {
            return "";
        }

        return value.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private String normalizeUrl(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        String normalized =
                value.trim()
                        .toLowerCase(Locale.ROOT)
                        .replaceFirst("^https?://", "")
                        .replaceFirst("^www\\.", "")
                        .replaceFirst("[?#].*$", "")
                        .replaceFirst("/+$", "")
                        .replaceFirst("\\.git$", "");

        return normalized.isBlank() ? null : normalized;
    }

    private String clean(String value) {
        if (value == null) {
            return null;
        }

        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authenticated user not found"
                        ));
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    private ResponseStatusException notFound(String message) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
    }

    private ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }
}