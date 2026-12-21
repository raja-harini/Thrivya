package com.example.thrivya.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "ai_prediction_records",
        indexes = {
                @Index(name = "idx_ai_prediction_user_created", columnList = "user_id, created_at"),
                @Index(name = "idx_ai_prediction_model_version", columnList = "model_version")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiPredictionRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    @Column(name = "prediction_id", nullable = false, unique = true, length = 36, updatable = false)
    private String predictionId;

    @Column(name = "prediction_type", nullable = false, length = 80, updatable = false)
    private String predictionType;

    @Column(name = "model_name", nullable = false, length = 100, updatable = false)
    private String modelName;

    @Column(name = "model_version", nullable = false, length = 100, updatable = false)
    private String modelVersion;

    @Column(name = "dataset_name", length = 180, updatable = false)
    private String datasetName;

    @Column(name = "predicted_label", nullable = false, length = 180, updatable = false)
    private String predictedLabel;

    @Column(name = "artifact_sha256", nullable = false, length = 64, updatable = false)
    private String artifactSha256;

    @Column(name = "input_sha256", nullable = false, length = 64, updatable = false)
    private String inputSha256;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    void beforeCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }
}
