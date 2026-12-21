package com.example.thrivya.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ValidatePredictionFeedbackRequest {

    @NotBlank
    @Pattern(regexp = "APPROVE|REJECT|NEEDS_REVIEW")
    private String decision;

    @Size(max = 2000)
    private String notes;
}
