package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * A reviewed, approved label derived from reviewer feedback.
 * This table intentionally stores only minimal structured label data,
 * never raw resume text or the full free-text feedback reason.
 */
@Entity
@Table(
        name = "validated_training_labels",
        indexes = {
                @Index(name = "idx_validated_label_task_created", columnList = "task, validated_at"),
                @Index(name = "idx_validated_label_prediction", columnList = "prediction_record_id")
        },
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_validated_label_feedback", columnNames = "feedback_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ValidatedTrainingLabel {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "feedback_id", nullable = false, updatable = false)
    private PredictionFeedback feedback;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "prediction_record_id", nullable = false, updatable = false)
    private AiPredictionRecord prediction;

    @Column(nullable = false, length = 100)
    private String task;

    @Column(name = "label_value", nullable = false, length = 180)
    private String labelValue;

    /** Minimal JSON payload containing task-specific corrections and provenance. */
    @Column(name = "label_payload", nullable = false, columnDefinition = "TEXT")
    private String labelPayload;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "validated_by_user_id", nullable = false, updatable = false)
    private User validatedBy;

    @Column(name = "validated_at", nullable = false, updatable = false)
    private Instant validatedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void beforeCreate() {
        if (validatedAt == null) validatedAt = Instant.now();
        if (createdAt == null) createdAt = Instant.now();
    }
}
