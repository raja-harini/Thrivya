package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name="interviewer_profiles", uniqueConstraints=@UniqueConstraint(name="uk_interviewer_profile_user",columnNames="user_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class InterviewerProfile {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch=FetchType.LAZY,optional=false)
    @JoinColumn(name="user_id",nullable=false,unique=true)
    private User user;

    // Compatibility mirror of User.organizationName for interviewer-directory queries.
    @Column(name="organization_name",length=180)
    private String organizationName;

    @Column(length=120)
    private String department;
}
