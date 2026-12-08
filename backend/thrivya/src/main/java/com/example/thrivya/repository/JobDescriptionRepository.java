package com.example.thrivya.repository;

import com.example.thrivya.model.JobDescription;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface JobDescriptionRepository extends JpaRepository<JobDescription, Long> {
    List<JobDescription> findAllByRecruiter_IdOrderByCreatedAtDesc(Long recruiterId);
    Optional<JobDescription> findByIdAndRecruiter_Id(Long id, Long recruiterId);
    List<JobDescription> findAllByStatusOrderByCreatedAtDesc(String status);
}
