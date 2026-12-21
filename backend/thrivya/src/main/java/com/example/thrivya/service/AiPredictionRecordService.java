package com.example.thrivya.service;

import com.example.thrivya.model.AiPredictionRecord;
import com.example.thrivya.model.User;
import com.example.thrivya.repository.AiPredictionRecordRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Persists prediction provenance for non-resume AI workflows.
 *
 * The current O*NET role ranker and skill-gap analyzer are deterministic,
 * dataset-backed baselines rather than separately trained model artifacts.
 * Their method + dataset configuration is fingerprinted as the artifact
 * provenance; no trained-model claim is made.
 */
@Service
@RequiredArgsConstructor
public class AiPredictionRecordService {

    private final AiPredictionRecordRepository predictionRepository;

    @Transactional
    public String record(
            User user,
            String predictionType,
            String modelName,
            String modelVersion,
            String datasetName,
            String predictedLabel,
            String artifactDescriptor,
            String inputDescriptor
    ) {
        String predictionId = UUID.randomUUID().toString();

        AiPredictionRecord record = AiPredictionRecord.builder()
                .user(user)
                .predictionId(predictionId)
                .predictionType(required(predictionType, "predictionType", 80))
                .modelName(required(modelName, "modelName", 100))
                .modelVersion(required(modelVersion, "modelVersion", 100))
                .datasetName(limit(datasetName, 180))
                .predictedLabel(required(predictedLabel, "predictedLabel", 180))
                .artifactSha256(sha256(required(artifactDescriptor, "artifactDescriptor", 4000)))
                .inputSha256(sha256(required(inputDescriptor, "inputDescriptor", 10000)))
                .build();

        predictionRepository.save(record);
        return predictionId;
    }

    private String sha256(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(
                    digest.digest(value.getBytes(StandardCharsets.UTF_8))
            );
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private String required(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(field + " must not be blank.");
        }
        return limit(value.trim(), maxLength);
    }

    private String limit(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength
                ? value
                : value.substring(0, maxLength);
    }
}
