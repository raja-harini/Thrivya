package com.example.thrivya.controller;

import com.example.thrivya.dto.request.LoginRequest;
import com.example.thrivya.dto.request.RegisterRequest;
import com.example.thrivya.dto.request.InterviewerRegisterRequest;
import com.example.thrivya.dto.response.AuthResponse;
import com.example.thrivya.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import com.example.thrivya.model.AccountRole;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(
            @Valid @RequestBody RegisterRequest registerRequest
    ) {
        if (registerRequest.getAccountRole() == AccountRole.TECH_INTERVIEWER) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Technical interviewers must register through /api/auth/register/interviewer with their organization profile");
        }
        AuthResponse authResponse =
                authService.registerUser(registerRequest);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(authResponse);
    }

    @PostMapping("/register/interviewer")
    public ResponseEntity<AuthResponse> registerInterviewer(@Valid @RequestBody InterviewerRegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.registerInterviewer(request));
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest loginRequest
    ) {
        return ResponseEntity.ok(
                authService.loginUser(loginRequest)
        );
    }
}