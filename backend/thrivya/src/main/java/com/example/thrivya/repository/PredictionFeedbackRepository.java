
package com.example.thrivya.repository;

import com.example.thrivya.model.PredictionFeedback;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface PredictionFeedbackRepository
        extends JpaRepository<PredictionFeedback, Long> {

    List<PredictionFeedback>
    findAllByPrediction_PredictionIdOrderByCreatedAtDesc(String predictionId);

    List<PredictionFeedback>
    findAllBySubmittedBy_IdOrderByCreatedAtDesc(Long userId);

    // Prevent concurrent validation of the same feedback record
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT pf FROM PredictionFeedback pf WHERE pf.id = :id")
    Optional<PredictionFeedback> findByIdForUpdate(@Param("id") Long id);

    // Retrieve feedback awaiting placement-cell review
    List<PredictionFeedback>
    findAllByValidationStatusInOrderByCreatedAtAsc(List<String> statuses);
}
