package com.example.thrivya.controller;

import com.example.thrivya.service.SkillNormalizationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Student-triggered, read-only skill normalization preview.
 * Student identity is taken from the authenticated security context.
 */
@RestController
@RequestMapping("/api/student/skills/normalization")
@RequiredArgsConstructor
public class SkillNormalizationController {

    private final SkillNormalizationService skillNormalizationService;

    @PostMapping("/preview")
    public ResponseEntity<Map<String, Object>> preview(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                skillNormalizationService.previewForStudent(
                        authentication.getName()
                )
        );
    }
}
