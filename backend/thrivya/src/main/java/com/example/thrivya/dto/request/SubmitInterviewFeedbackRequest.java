package com.example.thrivya.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;

@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class SubmitInterviewFeedbackRequest {
    @NotNull @Min(1) @Max(5) private Integer overallRating;
    @NotBlank @Size(min=5,max=5000) private String technicalStrengths;
    @NotBlank @Size(min=5,max=5000) private String improvementAreas;
    @NotBlank @Pattern(regexp="STRONG_YES|YES|HOLD|NO",message="Recommendation must be STRONG_YES, YES, HOLD or NO") private String recommendation;
    @NotBlank @Size(min=10,max=5000) private String limitations;
    private java.util.List<Long> evidenceArtifactIds = java.util.List.of();
    private java.util.List<java.util.Map<String,String>> questionFeedback = java.util.List.of();
}
