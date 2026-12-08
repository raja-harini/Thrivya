package com.example.thrivya.dto.response;

import lombok.*;
import com.fasterxml.jackson.annotation.JsonIgnore;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileShareResponse {

    private Long shareId;

    @JsonIgnore
    private Long studentId;

    private Long jobDescriptionId;

    private String companyName;

    private String jobTitle;

    private boolean shareSkillClaims;

    private boolean shareEvidenceArtifacts;

    private boolean shareReviewResults;

    private Instant createdAt;

    private Instant expiresAt;

    private Instant revokedAt;

    private boolean active;

    /*
     * Suggested values:
     * ACTIVE
     * EXPIRED
     * REVOKED
     * NOT_YET_ACTIVE
     */
    private String status;

    private String message;
}