package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * A placement group. Departments are persisted in the existing department
 * column as a comma-separated value so older databases do not need an
 * additional collection table just to create a group.
 */
@Entity
@Table(name = "placement_student_groups", indexes =
@Index(name = "idx_placement_group_owner", columnList = "created_by_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class StudentGroup {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 140)
    private String name;

    /** Persisted compatibility column. Contains all group departments. */
    @Column(length = 500)
    private String department;

    /** Runtime convenience property; not mapped to another database table. */
    @Transient
    @Builder.Default
    private List<String> departments = new ArrayList<>();

    @Column(name = "academic_year", length = 40)
    private String academicYear;

    @Column(name = "join_token", length = 64, updatable = false)
    private String joinToken;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_id", nullable = false, updatable = false)
    private User createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    @PreUpdate
    void beforeSave() {
        if (createdAt == null) createdAt = Instant.now();
        if (joinToken == null || joinToken.isBlank()) {
            joinToken = java.util.UUID.randomUUID().toString().replace("-", "");
        }
        if (departments != null && !departments.isEmpty()) {
            department = String.join(", ", departments);
        }
    }

    @PostLoad
    void afterLoad() {
        departments = department == null || department.isBlank()
                ? new ArrayList<>()
                : Arrays.stream(department.split("[,;]"))
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
    }

    public List<String> getDepartments() {
        if ((departments == null || departments.isEmpty()) && department != null && !department.isBlank()) {
            departments = Arrays.stream(department.split("[,;]"))
                    .map(String::trim).filter(value -> !value.isBlank()).distinct()
                    .collect(java.util.stream.Collectors.toCollection(ArrayList::new));
        }
        return departments == null ? List.of() : departments;
    }

    public void setDepartments(List<String> departments) {
        this.departments = departments == null ? new ArrayList<>() : new ArrayList<>(departments);
        this.department = String.join(", ", this.departments);
    }
}
