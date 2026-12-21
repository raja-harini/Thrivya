package com.example.thrivya.dto.request;

import jakarta.validation.constraints.*;
import lombok.*;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SubmitPredictionFeedbackRequest {

    @NotBlank
    @Pattern(regexp = "USEFULNESS|MATCH_RELEVANCE|SKILL_ASSESSMENT")
    private String feedbackType;

    @NotNull
    @Min(1)
    @Max(5)
    private Integer rating;

    @Size(max = 50)
    private List<@NotBlank @Size(max = 120) String> correctedSkills;

    @Size(max = 500)
    private String selectedRecommendation;

    @Size(max = 500)
    private String rejectedRecommendation;

    @NotBlank
    @Size(min = 5, max = 2000)
    private String reason;

    @Pattern(regexp = "ACCURATE|PARTIALLY_ACCURATE|INACCURATE|NOT_ASSESSED")
    private String outcome;
}
