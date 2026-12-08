package com.example.thrivya.repository;

import com.example.thrivya.model.InterviewFeedback;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface InterviewFeedbackRepository extends JpaRepository<InterviewFeedback,Long> {
    List<InterviewFeedback> findAllByStudent_IdAndInterviewer_IdOrderByCreatedAtDesc(Long studentId,Long interviewerId);
    List<InterviewFeedback> findAllByStudent_IdOrderByCreatedAtDesc(Long studentId);
}
