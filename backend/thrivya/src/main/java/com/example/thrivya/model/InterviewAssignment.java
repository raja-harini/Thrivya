package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(
        name = "interview_assignments",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_interview_reviewer_student",
                columnNames = {"reviewer_id", "student_id"}
        ),
        indexes = @Index(
                name = "idx_interview_assignment_student",
                columnList = "student_id"
        )
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class InterviewAssignment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "reviewer_id", nullable = false, updatable = false)
    private User reviewer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "student_id", nullable = false, updatable = false)
    private User student;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assigned_by_id", nullable = false)
    private User assignedBy;

    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;

    @Column(name = "revoked_at")
    private Instant revokedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "revoked_by_id")
    private User revokedBy;

    public void revoke(User recruiter) {
        this.active = false;
        this.revokedAt = Instant.now();
        this.revokedBy = recruiter;
    }

    public void reactivate(User recruiter) {
        this.active = true;
        this.revokedAt = null;
        this.revokedBy = null;
        this.assignedBy = recruiter;
    }

    @PrePersist
    void beforeCreate() {
        if (assignedAt == null) assignedAt = Instant.now();
    }
}
