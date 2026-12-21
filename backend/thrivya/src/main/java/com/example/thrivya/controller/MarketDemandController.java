package com.example.thrivya.controller;

import com.example.thrivya.service.MarketDemandService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * Authenticated, read-only market-demand endpoint for the current student.
 */
@RestController
@RequestMapping("/api/student/market-demand")
@RequiredArgsConstructor
public class MarketDemandController {

    private final MarketDemandService marketDemandService;

    @GetMapping
    public ResponseEntity<Map<String, Object>> getMarketDemand(
            Authentication authentication
    ) {
        return ResponseEntity.ok(
                marketDemandService.getForStudent(authentication.getName())
        );
    }
}
