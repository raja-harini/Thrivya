
package com.example.thrivya.controller;

import com.example.thrivya.dto.response.ConsentPolicyResponse;
import com.example.thrivya.dto.response.ConsentStatusResponse;
import com.example.thrivya.service.ConsentService;

import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/student/consent")
@RequiredArgsConstructor
public class ConsentController {

    private final ConsentService consentService;


    @GetMapping("/policy")
    public ResponseEntity<ConsentPolicyResponse> getActivePolicy() {

        return ResponseEntity.ok(
                consentService.getActivePolicy()
        );
    }


    @GetMapping("/status")
    public ResponseEntity<ConsentStatusResponse> getConsentStatus(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                consentService.getConsentStatus(
                        authentication.getName()
                )
        );
    }


    @PostMapping("/grant")
    public ResponseEntity<ConsentStatusResponse> grantConsent(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                consentService.grantConsent(
                        authentication.getName()
                )
        );
    }


    @PostMapping("/withdraw")
    public ResponseEntity<ConsentStatusResponse> withdrawConsent(
            Authentication authentication
    ) {

        return ResponseEntity.ok(
                consentService.withdrawConsent(
                        authentication.getName()
                )
        );
    }
}
