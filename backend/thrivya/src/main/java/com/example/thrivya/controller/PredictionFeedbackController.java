package com.example.thrivya.controller;

import com.example.thrivya.dto.request.SubmitPredictionFeedbackRequest;
import com.example.thrivya.service.PredictionFeedbackService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/ai/predictions")
@RequiredArgsConstructor
public class PredictionFeedbackController {

    private final PredictionFeedbackService predictionFeedbackService;

    @PostMapping("/{predictionId}/feedback")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> submitFeedback(
            Authentication authentication,
            @PathVariable String predictionId,
            @Valid @RequestBody SubmitPredictionFeedbackRequest request
    ) {
        return predictionFeedbackService.submit(
                authentication.getName(),
                predictionId,
                request
        );
    }
}
