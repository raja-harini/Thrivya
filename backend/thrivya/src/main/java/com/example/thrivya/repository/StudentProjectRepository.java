package com.example.thrivya.repository;

import com.example.thrivya.model.ProjectStatus;
import com.example.thrivya.model.StudentProject;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface StudentProjectRepository
        extends JpaRepository<StudentProject, Long> {

    List<StudentProject>
    findAllByUserIdOrderByCreatedAtDesc(Long userId);

    List<StudentProject>
    findAllByUserIdAndStatusOrderByCreatedAtDesc(
            Long userId,
            ProjectStatus status
    );

    /** Ownership-safe lookup: a student can only load their own project. */
    Optional<StudentProject> findByIdAndUserId(
            Long id,
            Long userId
    );

    boolean existsByUserIdAndProjectSuggestionId(
            Long userId,
            Long projectSuggestionId
    );
}