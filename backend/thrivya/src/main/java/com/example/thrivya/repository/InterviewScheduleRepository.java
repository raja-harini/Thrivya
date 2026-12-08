package com.example.thrivya.repository;
import com.example.thrivya.model.InterviewSchedule;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
public interface InterviewScheduleRepository extends JpaRepository<InterviewSchedule,Long> {
    List<InterviewSchedule> findAllByStudent_IdOrderByStartsAtDesc(Long studentId);
    List<InterviewSchedule> findAllByInterviewer_IdOrderByStartsAtDesc(Long interviewerId);
}
