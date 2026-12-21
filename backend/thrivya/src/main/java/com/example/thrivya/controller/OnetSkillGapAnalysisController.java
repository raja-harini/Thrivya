package com.example.thrivya.controller;

import com.example.thrivya.dto.response.OnetSkillGapAnalysisResponse;
import com.example.thrivya.service.OnetSkillGapAnalysisService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/student/skill-gaps/onet-analysis")
@RequiredArgsConstructor
public class OnetSkillGapAnalysisController {

    private final OnetSkillGapAnalysisService analysisService;

    /** Runs and saves a new O*NET-backed catalogue coverage analysis. */
    @PostMapping
    public ResponseEntity<OnetSkillGapAnalysisResponse> analyze(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                analysisService.analyzeForCurrentStudent(authentication.getName())
        );
    }

    /** Returns the latest saved O*NET analysis for the student's selected role. */
    @GetMapping("/latest")
    public ResponseEntity<OnetSkillGapAnalysisResponse> latest(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                analysisService.getLatestForCurrentStudent(authentication.getName())
        );
    }
}
