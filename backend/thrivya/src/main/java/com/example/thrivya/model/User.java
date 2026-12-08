package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@NoArgsConstructor
@AllArgsConstructor
@Getter
@Setter
@Entity
@Table(name = "users",
        uniqueConstraints = {
                @UniqueConstraint(columnNames = "email")
        })
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String userName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AccountRole accountRole;

    // Shared tenant boundary: college for STUDENT/PLACEMENT_CELL, company for RECRUITER/TECH_INTERVIEWER.
    @Column(name = "organization_name", length = 180)
    private String organizationName;


    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void beforeCreate(){
        if(createdAt == null){
            createdAt = LocalDateTime.now();
        }
        if(accountRole == null){
            accountRole = AccountRole.STUDENT;
        }
    }
}
