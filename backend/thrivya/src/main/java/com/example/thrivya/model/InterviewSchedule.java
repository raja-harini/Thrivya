package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name="interview_schedules", indexes={@Index(name="idx_interview_schedule_student",columnList="student_id"),@Index(name="idx_interview_schedule_interviewer",columnList="interviewer_id")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class InterviewSchedule {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="student_id",nullable=false,updatable=false) private User student;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="interviewer_id",nullable=false,updatable=false) private User interviewer;
    @Column(name="starts_at",nullable=false) private Instant startsAt;
    @Column(name="duration_minutes",nullable=false) private Integer durationMinutes;
    @Column(name="meeting_mode",nullable=false,length=30) private String meetingMode;
    @Column(name="meeting_link",length=1000) private String meetingLink;
    @Column(columnDefinition="TEXT") private String notes;
    @Column(nullable=false,length=20) @Builder.Default private String status="SCHEDULED";
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @PrePersist void beforeCreate(){if(createdAt==null)createdAt=Instant.now();}
}
