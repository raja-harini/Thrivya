package com.example.thrivya.repository;

import com.example.thrivya.model.ValidatedTrainingLabel;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ValidatedTrainingLabelRepository
        extends JpaRepository<ValidatedTrainingLabel, Long> {

    boolean existsByFeedback_Id(Long feedbackId);

    List<ValidatedTrainingLabel> findAllByOrderByValidatedAtDesc();
}
