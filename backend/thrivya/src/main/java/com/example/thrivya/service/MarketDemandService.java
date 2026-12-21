package com.example.thrivya.service;

import com.example.thrivya.model.CareerProfile;
import com.example.thrivya.model.ProfileSkill;
import com.example.thrivya.model.User;
import com.example.thrivya.repository.CareerProfileRepository;
import com.example.thrivya.repository.ProfileSkillRepository;
import com.example.thrivya.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Read-only Jobspiq market-demand view for the authenticated student.
 * Only active skill labels are sent to FastAPI; no resume/evidence text or IDs.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class MarketDemandService {

    private static final int MAX_DISTINCT_SKILLS = 100;

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final AiServiceClient aiServiceClient;

    public Map<String, Object> getForStudent(String authenticatedEmail) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Authenticated student account was not found."
                ));

        CareerProfile profile = profileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Create your career profile before viewing market-demand insights."
                ));

        List<ProfileSkill> activeSkills =
                profileSkillRepository.findAllByProfileIdWithSkill(profile.getId());

        Map<String, String> uniqueSkills = new LinkedHashMap<>();
        for (ProfileSkill profileSkill : activeSkills) {
            if (profileSkill.getSkill() == null
                    || profileSkill.getSkill().getCanonicalName() == null) {
                continue;
            }
            String label = profileSkill.getSkill().getCanonicalName().trim();
            if (!label.isEmpty()) {
                uniqueSkills.putIfAbsent(label.toLowerCase(Locale.ROOT), label);
            }
        }

        if (uniqueSkills.size() > MAX_DISTINCT_SKILLS) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Your profile contains more than 100 distinct active skills."
            );
        }

        try {
            Map<String, Object> result = aiServiceClient.getMarketDemand(
                    Map.of("skills", new ArrayList<>(uniqueSkills.values()))
            );
            if (result == null || result.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "The market intelligence service returned an empty response."
                );
            }
            return result;
        } catch (RestClientResponseException exception) {
            log.warn("FastAPI market-demand endpoint returned HTTP {}",
                    exception.getStatusCode().value());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Job-market insights are temporarily unavailable. "
                            + "Your profile has not been changed.",
                    exception
            );
        } catch (RestClientException exception) {
            log.warn("Could not reach FastAPI market-demand service ({}).",
                    exception.getClass().getSimpleName());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Job-market insights are temporarily unavailable. "
                            + "Your profile has not been changed.",
                    exception
            );
        }
    }
}
