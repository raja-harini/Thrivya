package com.example.thrivya.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import java.util.List;

@Getter @Setter
public class CreateJobRequest {
    @NotBlank @Size(max = 180)
    private String companyName;

    @NotBlank @Size(max = 180)
    private String title;

    @NotBlank @Size(max = 12000)
    private String description;

    @Size(max = 80)
    private List<@NotBlank @Size(max = 100) String> requiredSkills;

    @Size(max = 80)
    private List<@NotBlank @Size(max = 100) String> preferredSkills;

    @Size(max = 100)
    private String experienceLevel;
}
