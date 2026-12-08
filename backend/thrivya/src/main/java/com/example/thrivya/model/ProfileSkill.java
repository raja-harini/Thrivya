package com.example.thrivya.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
        name = "profile_skills",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_profile_skill_source",
                        columnNames = {
                                "profile_id",
                                "skill_id",
                                "source"
                        }
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProfileSkill {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "profile_id", nullable = false)
    private CareerProfile profile;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "skill_id", nullable = false)
    private Skill skill;

    /**
     * Examples:
     * RESUME_TEXT
     * MANUAL_INPUT
     * MANUAL_PROGRESS
     * STUDENT_PROJECT
     *
     * Resume refresh only modifies recognized resume sources.
     */
    @Column(name = "source", nullable = false, length = 64)
    private String source;

    /**
     * For RESUME_TEXT:
     * Stores extraction confidence.
     *
     * For MANUAL_PROGRESS:
     * Stores the student's self-reported progress percentage.
     *
     * This is not independently verified proficiency.
     */
    @Column(name = "confidence")
    private Double confidence;

    /**
     * Evidence belonging to this particular source.
     *
     * Resume evidence is replaced when the active resume is refreshed.
     * Manual progress evidence is retained as learning history.
     */
    @Column(name = "evidence_text", columnDefinition = "TEXT")
    private String evidenceText;

    /**
     * Inactive resume-derived rows are retained for history.
     *
     * Manual skills and progress are not deactivated by resume refresh.
     */
    @Builder.Default
    @Column(name = "active", nullable = false)
    private boolean active = true;
}