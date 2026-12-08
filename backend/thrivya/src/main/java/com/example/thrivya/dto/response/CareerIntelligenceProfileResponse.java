
package com.example.thrivya.dto.response;

import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CareerIntelligenceProfileResponse {

    @JsonIgnore
    private Long studentId;
    private String studentName;

    private Long careerProfileId;
    private Long selectedRoleId;
    private String selectedRoleTitle;

    private Instant generatedAt;
    private String profileBasis;

    private Integer totalRoleRequirements;
    private Integer requirementsWithSupportedEvidence;
    private Integer requirementsWithPartialEvidence;
    private Integer requirementsWithoutSupportedEvidence;

    private Double reviewedEvidenceCoveragePercentage;
    private String coverageExplanation;

    @Builder.Default
    private List<CareerSkillResponse> strengths = new ArrayList<>();

    @Builder.Default
    private List<CareerSkillResponse> developing = new ArrayList<>();

    @Builder.Default
    private List<CareerSkillResponse> roleEvidenceGaps = new ArrayList<>();

    @Builder.Default
    private List<CareerSkillResponse> additionalSkills = new ArrayList<>();

    @Builder.Default
    private List<String> limitations = new ArrayList<>();

    // Student-only context. Always null in recruiter responses.
    private CareerContextResponse context;

    // Null for the student's own view.
    // Recruiter responses may include their applicable grant.
    private ProfileShareResponse sharing;
}
