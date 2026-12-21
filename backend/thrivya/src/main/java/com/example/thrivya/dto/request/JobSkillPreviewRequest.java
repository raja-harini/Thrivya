package com.example.thrivya.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class JobSkillPreviewRequest {
    @NotBlank
    @Size(max = 180)
    private String title;

    @NotBlank
    @Size(max = 12000)
    private String description;
}
