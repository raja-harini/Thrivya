package com.example.thrivya.controller;

import com.example.thrivya.dto.request.ValidatePredictionFeedbackRequest;
import com.example.thrivya.service.TrainingLabelValidationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/placement/ai")
@RequiredArgsConstructor
@PreAuthorize("hasRole('PLACEMENT_CELL')")
public class TrainingLabelValidationController {

    private final TrainingLabelValidationService validationService;

    @PostMapping("/feedback/{feedbackId}/validation")
    public Map<String, Object> reviewFeedback(
            Authentication authentication,
            @PathVariable Long feedbackId,
            @Valid @RequestBody ValidatePredictionFeedbackRequest request
    ) {
        return validationService.review(authentication.getName(), feedbackId, request);
    }

    @GetMapping("/feedback/pending")
    public List<Map<String, Object>> listPendingFeedback() {
        return validationService.listPendingFeedback();
    }

    @GetMapping("/training-labels")
    public List<Map<String, Object>> listApprovedLabels() {
        return validationService.listApprovedLabels();
    }
}
