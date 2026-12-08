package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(
        name = "skill_claims",
        indexes = {
                @Index(
                        name = "idx_skill_claim_user",
                        columnList = "user_id"
                ),
                @Index(
                        name = "idx_skill_claim_user_skill",
                        columnList = "user_id, skill_id"
                ),
                @Index(
                        name = "idx_skill_claim_source",
                        columnList = "source_type, source_record_id"
                )
        }
)
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@AllArgsConstructor(access = AccessLevel.PRIVATE)
@Builder
public class SkillClaim {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "user_id",
            nullable = false,
            updatable = false
    )
    private User user;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "skill_id",
            nullable = false,
            updatable = false
    )
    private Skill skill;

    @Column(
            name = "claim_text",
            nullable = false,
            columnDefinition = "TEXT"
    )
    private String claimText;

    /*
     * Examples:
     * RESUME_TEXT
     * MANUAL_INPUT
     * MANUAL_PROGRESS
     * STUDENT_PROJECT
     * PROJECT_EVIDENCE
     */
    @Column(
            name = "source_type",
            nullable = false,
            updatable = false,
            length = 50
    )
    private String sourceType;

    /*
     * ID of the source record in its corresponding table.
     *
     * Examples:
     * Resume ID
     * SkillProgressUpdate ID
     * StudentProject ID
     *
     * This is a provenance reference, not a database
     * foreign key because the source can be in different tables.
     */
    @Column(
            name = "source_record_id"
    )
    private Long sourceRecordId;

    /**
     * Deduplicated provenance notes collected from resume versions,
     * manual skill entries, learning updates and student projects.
     * These notes preserve source context; they are not reviewer verification.
     */
    @Column(name = "source_provenance", columnDefinition = "TEXT")
    private String sourceProvenance;

    /**
     * Merge provenance by stable source key. Re-syncing the same source
     * replaces its old excerpt rather than adding another duplicate line.
     */
    public void mergeSourceProvenance(String incoming) {
        if (incoming == null || incoming.isBlank()) return;
        java.util.LinkedHashMap<String, String> sources = new java.util.LinkedHashMap<>();
        if (sourceProvenance != null && !sourceProvenance.isBlank()) {
            for (String line : sourceProvenance.split("\\R")) {
                if (!line.isBlank()) sources.put(provenanceKey(line), line.trim());
            }
        }
        for (String line : incoming.split("\\R")) {
            if (!line.isBlank()) sources.put(provenanceKey(line), line.trim());
        }
        sourceProvenance = String.join("\n", sources.values());
    }

    /** Merge distinct claim wording while retaining one canonical claim record. */
    public void mergeClaimText(String incoming) {
        if (incoming == null || incoming.isBlank()) return;
        java.util.LinkedHashSet<String> lines = new java.util.LinkedHashSet<>();
        if (claimText != null) {
            for (String line : claimText.split("\\R")) {
                if (!line.isBlank()) lines.add(line.trim());
            }
        }
        for (String line : incoming.split("\\R")) {
            if (!line.isBlank()) lines.add(line.trim());
        }
        claimText = String.join("\\n", lines);
    }

    /** Source categories contributing to this canonical claim, in first-seen order. */
    public java.util.List<String> getClaimSources() {
        java.util.LinkedHashSet<String> sources = new java.util.LinkedHashSet<>();
        if (sourceType != null && !sourceType.isBlank()) sources.add(sourceType);
        if (sourceProvenance != null) {
            for (String line : sourceProvenance.split("\\R")) {
                String trimmed = line.trim();
                int marker = trimmed.indexOf('#');
                if (marker > 0) sources.add(trimmed.substring(0, marker).trim());
            }
        }
        return java.util.List.copyOf(sources);
    }

    /** Keep the primary resume reference current after a new resume upload. */
    public void refreshPrimarySource(String sourceType, Long sourceRecordId) {
        if ("RESUME_TEXT".equals(sourceType)
                && "RESUME_TEXT".equals(this.sourceType)
                && sourceRecordId != null) {
            this.sourceRecordId = sourceRecordId;
        }
    }

    private String provenanceKey(String line) {
        String[] parts = line.split("\\s+\\|\\s+", 3);
        return parts.length >= 2 ? parts[0] + " | " + parts[1] : line.trim();
    }

    /*
     * If the student changes the claim, create a new claim
     * referencing the previous one.
     *
     * Previous evidence and reviews remain attached to
     * the previous claim.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "supersedes_claim_id",
            updatable = false
    )
    private SkillClaim supersedesClaim;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @PrePersist
    protected void beforeCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }
}