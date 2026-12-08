package com.example.thrivya.dto.request;
import jakarta.validation.constraints.NotBlank;import jakarta.validation.constraints.Size;import lombok.Getter;import lombok.Setter;
@Getter @Setter
public class InterviewerRegisterRequest extends RegisterRequest {
    @NotBlank(message="Organization name is required for technical interviewers") @Size(max=180) private String organizationName;
}
