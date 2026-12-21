package com.example.thrivya.repository;

import com.example.thrivya.model.AiPredictionRecord;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AiPredictionRecordRepository
        extends JpaRepository<AiPredictionRecord, Long> {

    List<AiPredictionRecord> findAllByUserIdOrderByCreatedAtDesc(Long userId);

    java.util.Optional<AiPredictionRecord> findByPredictionId(String predictionId);
}
