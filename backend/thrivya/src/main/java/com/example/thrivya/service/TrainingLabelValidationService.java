package com.example.thrivya.service;

import com.example.thrivya.dto.request.ValidatePredictionFeedbackRequest;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class TrainingLabelValidationService {

    private final UserRepository userRepository;
    private final PredictionFeedbackRepository feedbackRepository;
    private final ValidatedTrainingLabelRepository labelRepository;
    private final ObjectMapper objectMapper;

    @Transactional
    public Map<String, Object> review(
            String authenticatedEmail,
            Long feedbackId,
            ValidatePredictionFeedbackRequest request
    ) {
        User reviewer = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authenticated account not found."
                ));

        if (reviewer.getAccountRole() != AccountRole.PLACEMENT_CELL) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Only an authorized placement-cell account can validate training labels."
            );
        }

        PredictionFeedback feedback = feedbackRepository.findByIdForUpdate(feedbackId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Prediction feedback not found."
                ));

        String decision = request.getDecision();
        if ("APPROVE".equals(decision)) {
            approveAndCreateLabel(feedback, reviewer);
        } else if ("REJECT".equals(decision)) {
            if (labelRepository.existsByFeedback_Id(feedbackId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "An approved training label already exists."
                );
            }
            feedback.setValidated(true);
            feedback.setValidationStatus("REJECTED");
            feedback.setValidatedBy(reviewer);
            feedback.setValidatedAt(Instant.now());
        } else {
            if (labelRepository.existsByFeedback_Id(feedbackId)) {
                throw new ResponseStatusException(
                        HttpStatus.CONFLICT, "An approved training label cannot be moved back to review."
                );
            }
            feedback.setValidated(false);
            feedback.setValidationStatus("NEEDS_REVIEW");
            feedback.setValidatedBy(reviewer);
            feedback.setValidatedAt(null);
        }

        feedback.setValidationNotes(blankToNull(request.getNotes()));
        feedbackRepository.save(feedback);

        Map<String, Object> response = new LinkedHashMap<>();
        response.put("feedbackId", feedback.getId());
        response.put("predictionId", feedback.getPrediction().getPredictionId());
        response.put("decision", decision);
        response.put("validationStatus", feedback.getValidationStatus());
        response.put("validated", feedback.getValidated());
        response.put("trainingLabelCreated", "APPROVE".equals(decision));
        response.put("message", "APPROVE".equals(decision)
                ? "Feedback reviewed and a structured training label was created."
                : "Feedback review decision was recorded. No training label was created.");
        return response;
    }

    private void approveAndCreateLabel(PredictionFeedback feedback, User reviewer) {
        if (labelRepository.existsByFeedback_Id(feedback.getId())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT, "A training label already exists for this feedback."
            );
        }

        if (feedback.getReviewerRole() == AccountRole.STUDENT
                || "USEFULNESS".equals(feedback.getFeedbackType())) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Student usefulness feedback is product feedback, not a supervised training label."
            );
        }

        String outcome = feedback.getOutcome();
        if (outcome == null || outcome.isBlank() || "NOT_ASSESSED".equals(outcome)) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "An assessed outcome is required before feedback can become a training label."
            );
        }

        String predictionType = feedback.getPrediction().getPredictionType()
                .toLowerCase(Locale.ROOT);
        String task;
        String labelValue;
        Map<String, Object> payload = new LinkedHashMap<>();

        if (feedback.getReviewerRole() == AccountRole.RECRUITER
                && "MATCH_RELEVANCE".equals(feedback.getFeedbackType())) {
            if (!(predictionType.contains("match")
                    || predictionType.contains("role")
                    || predictionType.contains("recommend"))) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Recruiter match feedback can label only role, job-match or recommendation predictions."
                );
            }
            task = predictionType.contains("match")
                    ? "job_match_relevance"
                    : "role_recommendation_relevance";
            labelValue = switch (outcome) {
                case "ACCURATE" -> "RELEVANT";
                case "PARTIALLY_ACCURATE" -> "PARTIALLY_RELEVANT";
                case "INACCURATE" -> "NOT_RELEVANT";
                default -> throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY, "Unsupported recruiter outcome."
                );
            };
            payload.put("selectedRecommendation", feedback.getSelectedRecommendation());
            payload.put("rejectedRecommendation", feedback.getRejectedRecommendation());
        } else if (feedback.getReviewerRole() == AccountRole.TECH_INTERVIEWER
                && "SKILL_ASSESSMENT".equals(feedback.getFeedbackType())) {
            if (!(predictionType.contains("skill")
                    || predictionType.contains("gap")
                    || predictionType.contains("evidence"))) {
                throw new ResponseStatusException(
                        HttpStatus.UNPROCESSABLE_ENTITY,
                        "Interviewer skill feedback can label only skill, gap or evidence predictions."
                );
            }
            task = "skill_assessment";
            labelValue = outcome;
            List<String> correctedSkills = feedback.getCorrectedSkills() == null
                    ? List.of()
                    : Arrays.stream(feedback.getCorrectedSkills().split("\\R"))
                    .map(String::trim)
                    .filter(value -> !value.isBlank())
                    .distinct()
                    .collect(Collectors.toList());
            payload.put("correctedSkills", correctedSkills);
        } else {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "This feedback role and type combination is not eligible for training-label creation."
            );
        }

        payload.put("predictionType", feedback.getPrediction().getPredictionType());
        payload.put("modelName", feedback.getPrediction().getModelName());
        payload.put("modelVersion", feedback.getPrediction().getModelVersion());
        payload.put("reviewerRole", feedback.getReviewerRole().name());
        payload.put("feedbackType", feedback.getFeedbackType());

        String jsonPayload;
        try {
            jsonPayload = objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException exception) {
            throw new ResponseStatusException(
                    HttpStatus.INTERNAL_SERVER_ERROR, "Could not serialize validated label."
            );
        }

        Instant now = Instant.now();
        labelRepository.save(ValidatedTrainingLabel.builder()
                .feedback(feedback)
                .prediction(feedback.getPrediction())
                .task(task)
                .labelValue(labelValue)
                .labelPayload(jsonPayload)
                .validatedBy(reviewer)
                .validatedAt(now)
                .createdAt(now)
                .build());

        feedback.setValidated(true);
        feedback.setValidationStatus("APPROVED");
        feedback.setValidatedBy(reviewer);
        feedback.setValidatedAt(now);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listPendingFeedback() {
        return feedbackRepository.findAllByValidationStatusInOrderByCreatedAtAsc(
                        List.of("PENDING", "NEEDS_REVIEW"))
                .stream()
                .map(feedback -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("feedbackId", feedback.getId());
                    item.put("predictionId", feedback.getPrediction().getPredictionId());
                    item.put("predictionType", feedback.getPrediction().getPredictionType());
                    item.put("modelVersion", feedback.getPrediction().getModelVersion());
                    item.put("reviewerRole", feedback.getReviewerRole().name());
                    item.put("feedbackType", feedback.getFeedbackType());
                    item.put("rating", feedback.getRating());
                    item.put("outcome", feedback.getOutcome());
                    item.put("correctedSkills", feedback.getCorrectedSkills());
                    item.put("reason", feedback.getReason());
                    item.put("validationStatus", feedback.getValidationStatus());
                    item.put("trainingEligibleByType", isTrainingTaskEligible(feedback));
                    item.put("createdAt", feedback.getCreatedAt());
                    return item;
                })
                .toList();
    }

    private boolean isTrainingTaskEligible(PredictionFeedback feedback) {
        String predictionType = feedback.getPrediction().getPredictionType()
                .toLowerCase(Locale.ROOT);

        boolean recruiterTask =
                feedback.getReviewerRole() == AccountRole.RECRUITER
                        && "MATCH_RELEVANCE".equals(feedback.getFeedbackType())
                        && (predictionType.contains("match")
                        || predictionType.contains("role")
                        || predictionType.contains("recommend"));

        boolean interviewerTask =
                feedback.getReviewerRole() == AccountRole.TECH_INTERVIEWER
                        && "SKILL_ASSESSMENT".equals(feedback.getFeedbackType())
                        && (predictionType.contains("skill")
                        || predictionType.contains("gap")
                        || predictionType.contains("evidence"));

        return recruiterTask || interviewerTask;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listApprovedLabels() {
        return labelRepository.findAllByOrderByValidatedAtDesc().stream()
                .map(label -> {
                    Map<String, Object> item = new LinkedHashMap<>();
                    item.put("labelId", label.getId());
                    item.put("feedbackId", label.getFeedback().getId());
                    item.put("predictionId", label.getPrediction().getPredictionId());
                    item.put("task", label.getTask());
                    item.put("labelValue", label.getLabelValue());
                    item.put("labelPayload", label.getLabelPayload());
                    item.put("modelName", label.getPrediction().getModelName());
                    item.put("modelVersion", label.getPrediction().getModelVersion());
                    item.put("validatedAt", label.getValidatedAt());
                    return item;
                })
                .toList();
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
