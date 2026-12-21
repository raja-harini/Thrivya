package com.example.thrivya.service;

import com.example.thrivya.dto.response.ResourceResponse;
import com.example.thrivya.model.CareerProfile;
import com.example.thrivya.model.RecommendationType;
import com.example.thrivya.model.Resource;
import com.example.thrivya.model.SkillGap;
import com.example.thrivya.model.User;
import com.example.thrivya.repository.CareerProfileRepository;
import com.example.thrivya.repository.ResourceRepository;
import com.example.thrivya.repository.SkillGapRepository;
import com.example.thrivya.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriUtils;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class RecommendationService {

    private static final int MAX_RECOMMENDATIONS = 10;

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final SkillGapRepository skillGapRepository;
    private final ResourceRepository resourceRepository;

    /**
     * Returns curated resources for a skill that is still missing in the
     * authenticated student's latest skill-gap analysis. The browser cannot
     * choose another student's skill-gap context by supplying a profile ID.
     */
    @Transactional(readOnly = true)
    public List<ResourceResponse> getRecommendations(
            String authenticatedEmail,
            String skillName,
            RecommendationType type
    ) {
        if (skillName == null || skillName.isBlank()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A skill name is required."
            );
        }

        User user = userRepository.findByEmail(authenticatedEmail)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.UNAUTHORIZED,
                        "Authenticated student account was not found."
                ));

        CareerProfile profile = profileRepository
                .findByUserIdWithSelectedRole(user.getId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Create your career profile before viewing recommendations."
                ));

        if (profile.getSelectedRole() == null) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Select a target role and calculate your skill gaps first."
            );
        }

        Long roleId = profile.getSelectedRole().getId();
        Integer latestVersion = skillGapRepository.findLatestAnalysisVersion(
                profile.getId(),
                roleId
        );

        if (latestVersion == null || latestVersion <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Calculate skill gaps for your selected role before requesting learning recommendations."
            );
        }

        List<SkillGap> latestGaps = skillGapRepository
                .findAllByProfileIdAndRoleIdAndAnalysisVersionOrderByGapPercentageDescPriorityLevelAsc(
                        profile.getId(),
                        roleId,
                        latestVersion
                );

        SkillGap requestedGap = latestGaps.stream()
                .filter(gap -> gap.getSkill() != null)
                .filter(gap -> gap.getSkill().getCanonicalName() != null)
                .filter(gap -> gap.getSkill().getCanonicalName()
                        .trim().equalsIgnoreCase(skillName.trim()))
                .filter(gap -> gap.getGapPercentage() != null
                        && gap.getGapPercentage() > 0)
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "This skill is not an outstanding gap in your latest analysis. Refresh your skill-gap results."
                ));

        String canonicalSkill = requestedGap.getSkill().getCanonicalName();
        String reason = buildReason(requestedGap, profile.getSelectedRole().getTitle());

        List<Resource> storedResources = resourceRepository
                .findAllBySkillCanonicalNameIgnoreCaseAndTypeAndActiveTrueOrderByVerifiedDescIdAsc(
                        canonicalSkill,
                        type
                );

        if (!storedResources.isEmpty()) {
            return storedResources.stream()
                    .limit(MAX_RECOMMENDATIONS)
                    .map(resource -> toResponse(resource, "CURATED", reason))
                    .toList();
        }

        return List.of(createSearchRecommendation(canonicalSkill, type, reason));
    }

    private String buildReason(SkillGap gap, String roleTitle) {
        return "Recommended because " + gap.getSkill().getCanonicalName()
                + " has an outstanding " + Math.round(gap.getGapPercentage())
                + "% skill gap in your latest " + roleTitle + " analysis. "
                + "Use this resource to support learning; completing it alone does not verify proficiency.";
    }

    private ResourceResponse createSearchRecommendation(
            String skillName,
            RecommendationType type,
            String reason
    ) {
        String encodedSkill = UriUtils.encode(
                skillName,
                StandardCharsets.UTF_8
        );

        String url;
        String title;
        String provider;

        switch (type) {
            case VIDEO -> {
                url = "https://www.youtube.com/results?search_query="
                        + encodedSkill + "+tutorial";
                title = "Search video tutorials for " + skillName;
                provider = "YouTube Search";
            }
            case AUDIO -> {
                url = "https://open.spotify.com/search/" + encodedSkill;
                title = "Search audio resources for " + skillName;
                provider = "Spotify Search";
            }
            case DOCUMENT -> {
                url = "https://www.google.com/search?q="
                        + encodedSkill + "+official+documentation";
                title = "Search documentation for " + skillName;
                provider = "Web Search";
            }
            default -> throw new IllegalArgumentException(
                    "Unsupported recommendation type"
            );
        }

        return ResourceResponse.builder()
                .skillName(skillName)
                .type(type.name())
                .title(title)
                .url(url)
                .provider(provider)
                .description("Open current search results and choose a suitable learning resource.")
                .difficulty("BEGINNER")
                .verified(false)
                .source("LIVE_SEARCH")
                .reason(reason)
                .build();
    }

    private ResourceResponse toResponse(
            Resource resource,
            String source,
            String reason
    ) {
        return ResourceResponse.builder()
                .id(resource.getId())
                .skillName(resource.getSkill().getCanonicalName())
                .type(resource.getType().name())
                .title(resource.getTitle())
                .url(resource.getUrl())
                .provider(resource.getProvider())
                .description(resource.getDescription())
                .difficulty(resource.getDifficulty())
                .estimatedMinutes(resource.getEstimatedMinutes())
                .verified(resource.getVerified())
                .source(source)
                .reason(reason)
                .build();
    }
}
