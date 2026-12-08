package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;
import java.time.Instant;

@Entity
@Table(name="placement_student_group_members", uniqueConstraints=@UniqueConstraint(name="uk_placement_group_student", columnNames={"group_id","student_id"}), indexes=@Index(name="idx_placement_member_student", columnList="student_id"))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StudentGroupMember {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="group_id", nullable=false, updatable=false) private StudentGroup group;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="student_id", nullable=false, updatable=false) private User student;
    @Column(name="added_at", nullable=false, updatable=false) private Instant addedAt;
    @PrePersist void beforeCreate(){ if(addedAt==null) addedAt=Instant.now(); }
}
