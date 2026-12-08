package com.example.thrivya.repository;

import com.example.thrivya.model.InterviewAssignment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface InterviewAssignmentRepository
        extends JpaRepository<InterviewAssignment, Long> {

    List<InterviewAssignment> findAllByReviewer_IdAndActiveTrueOrderByAssignedAtDesc(Long reviewerId);

    List<InterviewAssignment> findAllByStudent_IdAndAssignedBy_IdAndActiveTrueOrderByAssignedAtDesc(
            Long studentId, Long recruiterId);

    List<InterviewAssignment> findAllByStudent_IdAndAssignedBy_IdOrderByAssignedAtDesc(
            Long studentId, Long recruiterId);

    Optional<InterviewAssignment> findByIdAndAssignedBy_Id(Long id, Long recruiterId);

    Optional<InterviewAssignment> findByReviewer_IdAndStudent_Id(Long reviewerId, Long studentId);

    boolean existsByReviewer_IdAndStudent_IdAndActiveTrue(Long reviewerId, Long studentId);

    boolean existsByStudent_IdAndReviewer_IdAndActiveTrue(Long studentId, Long reviewerId);
}
