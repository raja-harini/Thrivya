package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(name = "student_projects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentProject {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_suggestion_id")
    private ProjectSuggestion projectSuggestion;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "role_id")
    private Role role;

    @Enumerated(EnumType.STRING)
    @Column(name = "source_type", length = 20)
    private ProjectSourceType sourceType;

    @Column(nullable = false)
    private String title;

    /** Lower-case, whitespace-collapsed title used for duplicate detection. */
    @Column(name = "normalized_title", length = 300)
    private String normalizedTitle;

    @Column(name = "student_description", columnDefinition = "TEXT")
    private String studentDescription;

    @Column(name = "github_url", length = 1000)
    private String githubUrl;

    @Column(name = "live_demo_url", length = 1000)
    private String liveDemoUrl;

    @Column(name = "evidence_text", columnDefinition = "TEXT")
    private String evidenceText;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProjectStatus status;

    @Column(name = "started_at")
    private LocalDateTime startedAt;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void beforeCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }

        if (status == null) {
            status = ProjectStatus.SELECTED;
        }

        if (startedAt == null
                && status != ProjectStatus.SELECTED
                && status != ProjectStatus.SUGGESTED) {
            startedAt = LocalDateTime.now();
        }

        if (sourceType == null) {
            sourceType = projectSuggestion == null
                    ? ProjectSourceType.MANUAL
                    : ProjectSourceType.SUGGESTED;
        }
    }
}