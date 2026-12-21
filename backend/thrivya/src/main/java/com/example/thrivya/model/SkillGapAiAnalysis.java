package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * Stores an immutable snapshot of a Python/O*NET skill-gap analysis.
 * This is deliberately separate from SkillGap, whose fields represent
 * proficiency/evidence-oriented progress rather than catalogue coverage.
 */
@Entity
@Table(
        name = "skill_gap_ai_analyses",
        indexes = {
                @Index(name = "idx_skill_gap_ai_profile_role_created",
                        columnList = "profile_id, role_id, created_at")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillGapAiAnalysis {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "prediction_id", unique = true, length = 36)
    private String predictionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    private CareerProfile profile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "onet_soc_code", nullable = false, length = 32)
    private String onetSocCode;

    @Column(name = "occupation_title", nullable = false)
    private String occupationTitle;

    @Column(name = "dataset_version", nullable = false, length = 32)
    private String datasetVersion;

    @Column(name = "analysis_method", nullable = false, length = 100)
    private String analysisMethod;

    @Column(name = "overall_coverage_percent")
    private Double overallCoveragePercent;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "analysis_result", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> analysisResult;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void beforeInsert() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
