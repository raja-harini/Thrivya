package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "student_profiles", uniqueConstraints = @UniqueConstraint(name = "uk_student_profile_user", columnNames = "user_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudentProfile {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, unique = true)
    private User user;

    @Column(nullable = false, length = 120)
    private String department;

    @Column(name = "placement_status", nullable = false, length = 20)
    private String placementStatus;
}
