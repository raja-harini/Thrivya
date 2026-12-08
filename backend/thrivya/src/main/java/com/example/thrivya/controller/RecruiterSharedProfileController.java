package com.example.thrivya.controller;

import com.example.thrivya.dto.response.CareerIntelligenceProfileResponse;
import com.example.thrivya.dto.response.EvidenceDetailResponse;
import com.example.thrivya.service.CareerIntelligenceService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/recruiter/shared-profiles")
@RequiredArgsConstructor
public class RecruiterSharedProfileController {
    private final CareerIntelligenceService service;

    @GetMapping("/{shareId}/career-profile")
    public CareerIntelligenceProfileResponse getProfile(Authentication authentication,
                                                        @PathVariable Long shareId, @RequestParam(required = false) Long jobId) {
        return service.getRecruiterSharedProfile(authentication.getName(), shareId, jobId);
    }

    @GetMapping("/{shareId}/evidence/{artifactId}")
    public EvidenceDetailResponse getEvidence(Authentication authentication,
                                              @PathVariable Long shareId, @PathVariable Long artifactId, @RequestParam(required = false) Long jobId) {
        return service.getRecruiterSharedEvidence(authentication.getName(), shareId, artifactId, jobId);
    }
}
