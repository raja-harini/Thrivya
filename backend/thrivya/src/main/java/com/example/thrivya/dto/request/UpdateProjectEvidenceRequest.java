package com.example.thrivya.dto.request;

import com.example.thrivya.model.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UpdateProjectEvidenceRequest {

    @NotBlank(message = "Project description is required")
    @Size(max = 3000, message = "Description is too long")
    private String studentDescription;

    @Size(max = 1000, message = "GitHub URL is too long")
    @Pattern(
            regexp = "^(https?://\\S+)?$",
            message = "Enter a valid http or https URL"
    )
    private String githubUrl;

    @Size(max = 1000, message = "Demo URL is too long")
    @Pattern(
            regexp = "^(https?://\\S+)?$",
            message = "Enter a valid http or https URL"
    )
    private String liveDemoUrl;

    @Size(max = 3000, message = "Evidence details are too long")
    private String evidenceText;

    /** Students may use IN_PROGRESS, EVIDENCE_SUBMITTED or COMPLETED only. */
    private ProjectStatus status;
}