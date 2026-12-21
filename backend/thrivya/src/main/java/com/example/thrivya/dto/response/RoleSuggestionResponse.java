package com.example.thrivya.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RoleSuggestionResponse {

    /** Shared provenance ID for the complete ranked role-recommendation result. */
    private String predictionId;
    private Long roleId;
    private String title;
    private String description;
    private Double relevanceScore;
    private Integer rankNumber;
    private Boolean selected;

    // Explainability metadata is populated for O*NET-backed suggestions.
    private List<String> matchedSkills;
    private List<String> missingSkills;

    // Separate profile-label alignment from full-catalogue coverage.
    // profileSkillOverlapPercent is the accurate name for this metric.
    // profileAlignmentPercent remains as a compatibility alias.
    private Double profileSkillOverlapPercent;
    private Double profileAlignmentPercent;
    private Double technicalCoveragePercent;

    // Broad O*NET occupation reference used to support this THRIVYA role.
    private String onetSocCode;
    private String onetOccupationTitle;
    private Boolean sharedOnetOccupation;
    private Integer mappedThrivyaRoleCount;
    private Double essentialCoveragePercent;
    private Integer matchedInputSkillCount;
    private Integer inputSkillCount;

    // Provisional technology-key matches are never presented as confirmed.
    private List<String> provisionalMatchedSkills;
    private List<String> missingTechnicalSkills;
    private List<String> missingEssentialSkills;
    private Integer missingTechnicalSkillCount;
    private Integer missingEssentialSkillCount;

    private String rankingMethod;
    private String datasetVersion;
    private String scoreExplanation;
}
