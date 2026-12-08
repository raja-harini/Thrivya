package com.example.thrivya.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectSkillEvidenceResponse {

    private String skillName;

    /** PLANNED, SELF_REPORTED, SUBMITTED, or VERIFIED. */
    private String evidenceStatus;
}