
package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.Instant;

/**
 * Feedback about a specific AI prediction.
 * Raw prediction inputs are not copied here.
 */
@Entity
@Table(
        name = "prediction_feedback",
        indexes = {
                @Index(
                        name = "idx_prediction_feedback_prediction",
                        columnList = "prediction_record_id, created_at"
                ),
                @Index(
                        name = "idx_prediction_feedback_submitter",
                        columnList = "submitted_by_user_id, created_at"
                ),
                @Index(
                        name = "idx_prediction_feedback_subject",
                        columnList = "subject_user_id, created_at"
                ),
                @Index(
                        name = "idx_prediction_feedback_validation",
                        columnList = "validation_status, created_at"
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PredictionFeedback {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "prediction_record_id",
            nullable = false,
            updatable = false
    )
    private AiPredictionRecord prediction;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "submitted_by_user_id",
            nullable = false,
            updatable = false
    )
    private User submittedBy;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "subject_user_id",
            nullable = false,
            updatable = false
    )
    private User subjectUser;

    @Enumerated(EnumType.STRING)
    @Column(
            name = "reviewer_role",
            nullable = false,
            length = 32,
            updatable = false
    )
    private AccountRole reviewerRole;

    @Column(
            name = "feedback_type",
            nullable = false,
            length = 40,
            updatable = false
    )
    private String feedbackType;

    @Column(nullable = false)
    private Integer rating;

    @Column(name = "corrected_skills", columnDefinition = "TEXT")
    private String correctedSkills;

    @Column(name = "selected_recommendation", length = 500)
    private String selectedRecommendation;

    @Column(name = "rejected_recommendation", length = 500)
    private String rejectedRecommendation;

    @Column(nullable = false, length = 2000)
    private String reason;

    @Column(length = 40)
    private String outcome;

    /**
     * Indicates whether the feedback has completed validation.
     */
    @Builder.Default
    @Column(name = "validated", nullable = false)
    private Boolean validated = false;

    /**
     * Current training-label validation status.
     * Possible values: PENDING, APPROVED, REJECTED, NEEDS_REVIEW.
     */
    @Builder.Default
    @Column(
            name = "validation_status",
            nullable = false,
            length = 30
    )
    private String validationStatus = "PENDING";

    /**
     * Placement-cell user who reviewed this feedback.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "validated_by_user_id")
    private User validatedBy;

    @Column(name = "validated_at")
    private Instant validatedAt;

    @Column(name = "validation_notes", length = 2000)
    private String validationNotes;

    @Column(
            name = "created_at",
            nullable = false,
            updatable = false
    )
    private Instant createdAt;

    @PrePersist
    void beforeCreate() {

        if (createdAt == null) {
            createdAt = Instant.now();
        }

        if (validated == null) {
            validated = false;
        }

        if (validationStatus == null || validationStatus.isBlank()) {
            validationStatus = "PENDING";
        }
    }
}
