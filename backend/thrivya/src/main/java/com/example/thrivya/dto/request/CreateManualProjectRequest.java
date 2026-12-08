package com.example.thrivya.dto.request;

import com.example.thrivya.model.ProjectStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CreateManualProjectRequest {

    @NotBlank(message = "Project title is required")
    @Size(max = 150, message = "Title must be 150 characters or fewer")
    private String title;

    @NotBlank(message = "Project description is required")
    @Size(
            min = 20,
            max = 3000,
            message = "Description must be between 20 and 3000 characters"
    )
    private String studentDescription;

    @NotEmpty(message = "Add at least one skill used in this project")
    @Size(max = 15, message = "Add at most 15 skills")
    private List<
            @NotBlank(message = "Skill names cannot be blank")
            @Size(max = 60, message = "Each skill must be 60 characters or fewer")
                    String> skills;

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

    /** IN_PROGRESS, EVIDENCE_SUBMITTED or COMPLETED. Defaults to IN_PROGRESS. */
    private ProjectStatus status;
}