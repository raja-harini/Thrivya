package com.example.thrivya.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentProjectResponse {

    private Long studentProjectId;
    private Long projectSuggestionId;
    private String sourceType;
    private String title;
    private String roleTitle;
    private String status;
    private String studentDescription;
    private String githubUrl;
    private String liveDemoUrl;
    private String evidenceText;

    /** Skill names only. Kept so the older React code keeps working. */
    private List<String> skills;

    /** Skill names with their evidence status. */
    private List<ProjectSkillEvidenceResponse> skillEvidence;

    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    private LocalDateTime createdAt;
}