package com.example.thrivya.service;

import com.example.thrivya.dto.request.SubmitPredictionFeedbackRequest;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PredictionFeedbackService {

    private final EvidenceAccessService access;
    private final UserRepository userRepository;
    private final AiPredictionRecordRepository predictionRepository;
    private final PredictionFeedbackRepository feedbackRepository;
    private final ProfileShareGrantRepository shareRepository;

    @Transactional
    public Map<String, Object> submit(
            String authenticatedEmail,
            String predictionId,
            SubmitPredictionFeedbackRequest request
    ) {
        User actor = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED, "Authenticated account not found."
                ));

        AiPredictionRecord prediction = predictionRepository.findByPredictionId(predictionId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Prediction record not found."
                ));

        User subject = prediction.getUser();
        AccountRole role = actor.getAccountRole();
        String expectedType;

        if (role == AccountRole.STUDENT) {
            if (!actor.getId().equals(subject.getId())) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Students can submit feedback only for their own predictions."
                );
            }
            expectedType = "USEFULNESS";
        } else if (role == AccountRole.RECRUITER) {
            access.requireApprovedRecruiter(actor.getId());
            boolean activeShareAllowsClaims = shareRepository
                    .findActiveGrants(subject.getId(), actor.getId(), Instant.now())
                    .stream()
                    .anyMatch(grant -> grant.isActiveAt(Instant.now()) && grant.isShareSkillClaims());
            if (!activeShareAllowsClaims) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "An active candidate share with skill-claim permission is required."
                );
            }
            expectedType = "MATCH_RELEVANCE";
        } else if (role == AccountRole.TECH_INTERVIEWER) {
            User interviewer = access.requireActor(authenticatedEmail, "TECH_INTERVIEWER");
            access.requireReviewerAssignment(interviewer, subject.getId());
            expectedType = "SKILL_ASSESSMENT";
        } else {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "This account role cannot submit prediction feedback."
            );
        }

        if (!expectedType.equals(request.getFeedbackType())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Your account role must submit feedback type " + expectedType + "."
            );
        }

        String correctedSkills = request.getCorrectedSkills() == null
                ? null
                : request.getCorrectedSkills().stream()
                .map(String::trim)
                .filter(value -> !value.isBlank())
                .distinct()
                .collect(Collectors.joining("\n"));

        PredictionFeedback saved = feedbackRepository.save(
                PredictionFeedback.builder()
                        .prediction(prediction)
                        .submittedBy(actor)
                        .subjectUser(subject)
                        .reviewerRole(role)
                        .feedbackType(request.getFeedbackType())
                        .rating(request.getRating())
                        .correctedSkills(correctedSkills)
                        .selectedRecommendation(blankToNull(request.getSelectedRecommendation()))
                        .rejectedRecommendation(blankToNull(request.getRejectedRecommendation()))
                        .reason(request.getReason().trim())
                        .outcome(blankToNull(request.getOutcome()))
                        .validated(false)
                        .build()
        );

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("feedbackId", saved.getId());
        result.put("predictionId", prediction.getPredictionId());
        result.put("feedbackType", saved.getFeedbackType());
        result.put("reviewerRole", saved.getReviewerRole().name());
        result.put("rating", saved.getRating());
        result.put("validated", false);
        result.put("createdAt", saved.getCreatedAt());
        result.put("message", "Feedback recorded. It is unverified and will not be used for training until Phase 5.3 validation.");
        return result;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
