package com.example.thrivya.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OnetSkillGapAnalysisResponse {

    private Long analysisId;
    private String predictionId;
    private Long profileId;
    private Long roleId;
    private String roleTitle;
    private String onetSocCode;
    private String occupationTitle;
    private String datasetVersion;
    private String analysisMethod;
    private Double overallCoveragePercent;
    private Map<String, Object> analysisResult;
    private LocalDateTime createdAt;
}
