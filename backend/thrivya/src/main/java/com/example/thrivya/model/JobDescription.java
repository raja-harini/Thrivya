package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

@Entity
@Table(name = "recruiter_job_descriptions",
        indexes = @Index(name = "idx_recruiter_job_owner", columnList = "recruiter_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class JobDescription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "recruiter_id", nullable = false, updatable = false)
    private User recruiter;

    @Column(name = "company_name", nullable = true, length = 180)
    private String companyName;

    @Column(nullable = false, length = 180)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(name = "required_skills", nullable = false, columnDefinition = "TEXT")
    private String requiredSkillsText;

    @Column(name = "preferred_skills", columnDefinition = "TEXT")
    private String preferredSkillsText;

    @Column(name = "experience_level", length = 100)
    private String experienceLevel;

    @Column(nullable = false, length = 20)
    @Builder.Default
    private String status = "OPEN";

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void beforeCreate() {
        if (createdAt == null) createdAt = Instant.now();
        if (status == null || status.isBlank()) status = "OPEN";
    }
}
