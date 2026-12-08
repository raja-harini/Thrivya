package com.example.thrivya.service;

import com.example.thrivya.dto.request.LoginRequest;
import com.example.thrivya.dto.request.RegisterRequest;
import com.example.thrivya.dto.response.AuthResponse;
import com.example.thrivya.model.User;
import com.example.thrivya.repository.UserRepository;
import com.example.thrivya.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final com.example.thrivya.repository.InterviewerProfileRepository interviewerProfileRepository;
    private final com.example.thrivya.repository.StudentProfileRepository studentProfileRepository;

    @Transactional
    public AuthResponse registerUser(
            RegisterRequest registerRequest
    ) {
        /*
         * Repeat the format check after trimming. The DTO already checks
         * the input, while this protects the service if it is called
         * from another code path later.
         */
        String userName =
                normalizeName(registerRequest.getUserName());

        String email =
                normalizeEmail(registerRequest.getEmail());

        if (userRepository.existsByEmail(email)) {
            throw new IllegalArgumentException(
                    "An account with this email already exists"
            );
        }

        validateOrganizationFields(registerRequest);

        User user = new User();
        user.setOrganizationName(registerRequest.getOrganizationName().trim());
        user.setUserName(userName);
        user.setEmail(email);
        user.setPassword(
                passwordEncoder.encode(
                        registerRequest.getPassword()
                )
        );
        user.setAccountRole(
                registerRequest.getAccountRole()
        );

        User savedUser = userRepository.save(user);

        if (savedUser.getAccountRole() == com.example.thrivya.model.AccountRole.STUDENT) {
            studentProfileRepository.save(com.example.thrivya.model.StudentProfile.builder()
                    .user(savedUser)
                    .department(blankToNull(registerRequest.getDepartment()))
                    .placementStatus(registerRequest.getPlacementStatus().trim().toUpperCase(Locale.ROOT))
                    .build());
        } else if (savedUser.getAccountRole() == com.example.thrivya.model.AccountRole.TECH_INTERVIEWER) {
            interviewerProfileRepository.save(com.example.thrivya.model.InterviewerProfile.builder()
                    .user(savedUser)
                    .organizationName(savedUser.getOrganizationName())
                    .department(blankToNull(registerRequest.getDepartment()))
                    .build());
        }

        UserDetails userDetails =
                org.springframework.security.core.userdetails.User
                        .withUsername(savedUser.getEmail())
                        .password(savedUser.getPassword())
                        .roles(
                                savedUser.getAccountRole().name()
                        )
                        .build();

        String token =
                jwtService.generateToken(userDetails);

        return new AuthResponse(
                token,
                savedUser.getId(),
                savedUser.getUserName(),
                savedUser.getEmail(),
                savedUser.getAccountRole()
        );
    }


    @Transactional
    public AuthResponse registerInterviewer(com.example.thrivya.dto.request.InterviewerRegisterRequest request) {
        RegisterRequest common = new RegisterRequest();
        common.setUserName(request.getUserName()); common.setEmail(request.getEmail()); common.setPassword(request.getPassword());
        common.setAccountRole(com.example.thrivya.model.AccountRole.TECH_INTERVIEWER);
        common.setOrganizationName(request.getOrganizationName());
        common.setDepartment(request.getDepartment());
        return registerUser(common);
    }

    @Transactional(readOnly = true)
    public AuthResponse loginUser(
            LoginRequest loginRequest
    ) {
        String email =
                normalizeEmail(loginRequest.getEmail());

        authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        email,
                        loginRequest.getPassword()
                )
        );

        User user =
                userRepository.findByEmail(email)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "User account was not found"
                                )
                        );

        UserDetails userDetails =
                org.springframework.security.core.userdetails.User
                        .withUsername(user.getEmail())
                        .password(user.getPassword())
                        .roles(user.getAccountRole().name())
                        .build();

        String token =
                jwtService.generateToken(userDetails);

        return new AuthResponse(
                token,
                user.getId(),
                user.getUserName(),
                user.getEmail(),
                user.getAccountRole()
        );
    }


    private void validateOrganizationFields(RegisterRequest request) {
        if (request.getAccountRole() == null) throw new IllegalArgumentException("Account role is required");
        String org = blankToNull(request.getOrganizationName());
        if (org == null) throw new IllegalArgumentException("Organization name is required");
        switch (request.getAccountRole()) {
            case STUDENT -> {
                if (blankToNull(request.getDepartment()) == null) throw new IllegalArgumentException("Department is required for students");
                String status = blankToNull(request.getPlacementStatus());
                if (status == null || !(status.equalsIgnoreCase("PLACED") || status.equalsIgnoreCase("UNPLACED")))
                    throw new IllegalArgumentException("Placement status must be PLACED or UNPLACED");
            }
            case TECH_INTERVIEWER -> {
                if (blankToNull(request.getDepartment()) == null) throw new IllegalArgumentException("Department is required for technical interviewers");
                if (blankToNull(request.getPlacementStatus()) != null) throw new IllegalArgumentException("Placement status is only applicable to students");
            }
            case PLACEMENT_CELL, RECRUITER -> {
                if (blankToNull(request.getDepartment()) != null) throw new IllegalArgumentException("Department is not applicable to this role");
                if (blankToNull(request.getPlacementStatus()) != null) throw new IllegalArgumentException("Placement status is only applicable to students");
            }
        }
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private String normalizeName(String rawName) {
        if (rawName == null) {
            throw new IllegalArgumentException(
                    "Name is required"
            );
        }

        /*
         * Trim outer whitespace. Internal repeated spaces remain
         * invalid according to the validation rule.
         */
        String name = rawName.trim();

        if (!name.matches("^[\\p{L}]+(?: [\\p{L}]+)*$")) {
            throw new IllegalArgumentException(
                    "Name may contain letters and single spaces only"
            );
        }

        return name;
    }

    private String normalizeEmail(String rawEmail) {
        if (rawEmail == null) {
            throw new IllegalArgumentException(
                    "Email is required"
            );
        }

        return rawEmail
                .trim()
                .toLowerCase(Locale.ROOT);
    }
}