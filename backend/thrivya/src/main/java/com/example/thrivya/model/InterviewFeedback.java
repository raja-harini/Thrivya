package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name="interview_feedback", indexes={@Index(name="idx_interview_feedback_student",columnList="student_id"),@Index(name="idx_interview_feedback_interviewer",columnList="interviewer_id")})
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class InterviewFeedback {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="student_id",nullable=false,updatable=false) private User student;
    @ManyToOne(fetch=FetchType.LAZY,optional=false) @JoinColumn(name="interviewer_id",nullable=false,updatable=false) private User interviewer;
    @Column(name="target_role",length=180) private String targetRole;
    @Column(name="overall_rating",nullable=false) private Integer overallRating;
    @Column(name="technical_strengths",nullable=false,columnDefinition="TEXT") private String technicalStrengths;
    @Column(name="improvement_areas",nullable=false,columnDefinition="TEXT") private String improvementAreas;
    @Column(name="recommendation",nullable=false,length=40) private String recommendation;
    @Column(name="limitations",nullable=false,columnDefinition="TEXT") private String limitations;
    @Column(name="evidence_artifact_ids",columnDefinition="TEXT") private String evidenceArtifactIds;
    @Column(name="question_feedback_json",columnDefinition="TEXT") private String questionFeedbackJson;
    @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
    @PrePersist void beforeCreate(){if(createdAt==null)createdAt=Instant.now();}
}
