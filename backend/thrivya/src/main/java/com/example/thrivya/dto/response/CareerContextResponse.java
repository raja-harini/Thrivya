
package com.example.thrivya.dto.response;

import lombok.*;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerContextResponse {

    @Builder.Default
    private List<ContextSkill> profileSkills = new ArrayList<>();

    @Builder.Default
    private List<ContextProject> projects = new ArrayList<>();

    @Builder.Default
    private List<ContextProgress> progressUpdates = new ArrayList<>();

    @Builder.Default
    private List<ContextGap> roleRequirementCoverage = new ArrayList<>();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ContextSkill {
        private String skillName;
        private String source;
        private Double extractionConfidence;
        private String evidenceText;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ContextProject {
        private Long projectId;
        private String title;
        private String status;
        private String sourceType;
        private String studentDescription;
        private String evidenceText;
        private String githubUrl;
        private String liveDemoUrl;
        /** True only when project-specific details are present. */
        private boolean projectDetailsProvided;
        private boolean repositoryReferenceProvided;
        private boolean liveDemoReferenceProvided;
        private boolean projectEvidenceTextProvided;
        /** Formal artifacts attached to project-sourced skill claims. */
        private int formalSkillEvidenceArtifactCount;
        private int reviewedSkillEvidenceArtifactCount;
        private int supportedSkillEvidenceArtifactCount;
        /** @deprecated use projectEvidenceTextProvided and artifact counts. */
        @Deprecated
        private boolean evidenceSubmitted;
        private LocalDateTime startedAt;
        private LocalDateTime completedAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ContextProgress {
        private String skillName;
        private String updateText;
        private Double reportedLevel;
        private LocalDateTime createdAt;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    @Builder
    public static class ContextGap {
        private String skillName;
        private Integer priorityLevel;
        private Double gapPercentage;
        private String status;
    }
}
