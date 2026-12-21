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
 * Produces a read-only preview of taxonomy matches for the authenticated
 * student's currently active profile skills.
 *
 * Only skill labels are sent to FastAPI. Resume text, evidence text, user IDs,
 * and other profile fields are deliberately excluded.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SkillNormalizationService {

    private static final int MAX_DISTINCT_SKILLS = 100;

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final AiServiceClient aiServiceClient;

    public Map<String, Object> previewForStudent(String authenticatedEmail) {
        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Authenticated student account was not found."
                ));

        CareerProfile profile = profileRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Create your career profile before previewing skill normalization."
                ));

        List<ProfileSkill> activeSkills =
                profileSkillRepository.findAllByProfileIdWithSkill(profile.getId());

        // Preserve original display labels and insertion order while
        // preventing duplicate aliases from inflating the request.
        Map<String, String> uniqueSkills = new LinkedHashMap<>();

        for (ProfileSkill profileSkill : activeSkills) {
            if (profileSkill.getSkill() == null
                    || profileSkill.getSkill().getCanonicalName() == null) {
                continue;
            }

            String skillName = profileSkill.getSkill().getCanonicalName().trim();
            if (skillName.isEmpty()) {
                continue;
            }

            String key = skillName.toLowerCase(Locale.ROOT);
            uniqueSkills.putIfAbsent(key, skillName);
        }

        if (uniqueSkills.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No active profile skills are available to normalize."
            );
        }

        if (uniqueSkills.size() > MAX_DISTINCT_SKILLS) {
            throw new ResponseStatusException(
                    HttpStatus.UNPROCESSABLE_ENTITY,
                    "Your profile contains more than 100 distinct active skills. "
                            + "Reduce the list before requesting a preview."
            );
        }

        Map<String, Object> request = new LinkedHashMap<>();
        request.put("skills", new ArrayList<>(uniqueSkills.values()));

        try {
            Map<String, Object> result = aiServiceClient.normalizeSkills(request);

            if (result == null || result.isEmpty()) {
                throw new ResponseStatusException(
                        HttpStatus.SERVICE_UNAVAILABLE,
                        "The skill normalization service returned an empty response."
                );
            }

            return result;
        } catch (RestClientResponseException exception) {
            // Log the upstream status, but do not expose internal response bodies to the student.
            log.warn("FastAPI skill normalization returned HTTP {}",
                    exception.getStatusCode().value());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Skill normalization is temporarily unavailable. "
                            + "Your profile has not been changed.",
                    exception
            );
        } catch (RestClientException exception) {
            // Includes connection-refused and timeout failures.
            log.warn("Could not reach FastAPI skill normalization service ({}).",
                    exception.getClass().getSimpleName());
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Skill normalization is temporarily unavailable. "
                            + "Your profile has not been changed.",
                    exception
            );
        }
    }
}
