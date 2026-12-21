package com.example.thrivya.service;

import com.example.thrivya.dto.response.RoleSuggestionResponse;
import com.example.thrivya.dto.response.SelectedRoleResponse;
import com.example.thrivya.model.CareerProfile;
import com.example.thrivya.model.Role;
import com.example.thrivya.model.RoleSuggestion;
import com.example.thrivya.model.User;
import com.example.thrivya.model.RoleOnetMapping;
import com.example.thrivya.repository.CareerProfileRepository;
import com.example.thrivya.repository.ProfileSkillRepository;
import com.example.thrivya.repository.RoleRepository;
import com.example.thrivya.repository.RoleSuggestionRepository;
import com.example.thrivya.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.HashMap;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RoleService {

    private final UserRepository userRepository;
    private final CareerProfileRepository profileRepository;
    private final ProfileSkillRepository profileSkillRepository;
    private final RoleRepository roleRepository;
    private final RoleSuggestionRepository suggestionRepository;
    private final RoleSuggestionPersistenceService roleSuggestionPersistenceService;
    private final SkillGapService skillGapService;
    private final AiServiceClient aiServiceClient;
    private final RoleOnetMappingService roleOnetMappingService;
    private final AiPredictionRecordService aiPredictionRecordService;

    /**
     * Generates a maximum of five role suggestions
     * based on the student's current active normalized skills.
     * The profile skill-overlap percentage is not a role-fit probability.
     */
    public List<RoleSuggestionResponse> suggestRoles(
            String email
    ) {
        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserId(user.getId())
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Set up your career profile first"
                                ));

        Set<String> userSkillNames =
                profileSkillRepository
                        .findAllByProfileId(profile.getId())
                        .stream()
                        .filter(profileSkill ->
                                profileSkill.getSkill() != null
                        )
                        .map(profileSkill ->
                                profileSkill.getSkill()
                                        .getCanonicalName()
                                        .trim()
                        )
                        .filter(skillName -> !skillName.isBlank())
                        .collect(Collectors.toSet());

        if (userSkillNames.isEmpty()) {
            throw new IllegalArgumentException(
                    "Add skills or upload a resume before requesting role suggestions"
            );
        }

        // Load human-approved mappings first. Restrict Python ranking to this
        // allow-list so unrelated high-scoring O*NET occupations are excluded.
        List<RoleOnetMapping> latestApprovedMappings =
                roleOnetMappingService.findAllApprovedMappingsForLatestDataset();

        if (latestApprovedMappings.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Role recommendations are not ready: no THRIVYA-to-O*NET "
                            + "mappings are approved for the latest O*NET dataset."
            );
        }

        Map<String, Integer> approvedCountByRole = new HashMap<>();
        for (RoleOnetMapping mapping : latestApprovedMappings) {
            approvedCountByRole.merge(
                    mapping.roleTitle().toLowerCase(Locale.ROOT),
                    1,
                    Integer::sum
            );
        }

        if (approvedCountByRole.values().stream().anyMatch(count -> count > 1)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "At least one THRIVYA role has multiple approved O*NET mappings. "
                            + "Keep one approved occupation mapping per role for this release."
            );
        }

        List<String> approvedOnetCodes = latestApprovedMappings.stream()
                .map(RoleOnetMapping::onetSocCode)
                .distinct()
                .sorted()
                .toList();

        Map<String, Object> aiResponse;
        try {
            aiResponse = aiServiceClient.rankRoles(
                    Map.of(
                            "skills", userSkillNames.stream().sorted().toList(),
                            "limit", approvedOnetCodes.size(),
                            "onet_soc_codes", approvedOnetCodes
                    )
            );
        } catch (RuntimeException exception) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The THRIVYA role intelligence service is unavailable. "
                            + "No mock recommendation fallback was used.",
                    exception
            );
        }

        if (aiResponse == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The role intelligence service returned an empty response."
            );
        }

        String datasetVersion = String.valueOf(
                aiResponse.getOrDefault("dataset_version", "")
        );
        String rankingMethod = String.valueOf(
                aiResponse.getOrDefault("ranking_method", "unknown")
        );
        String scoreExplanation = String.valueOf(
                aiResponse.getOrDefault(
                        "score_interpretation",
                        "Weighted overlap with O*NET occupation requirements."
                )
        );

        // Validate that the mapping snapshot is exactly the one used by
        // FastAPI. This also detects a reference-data refresh during inference.
        List<RoleOnetMapping> approvedMappings =
                roleOnetMappingService.findAllApprovedMappings(datasetVersion);

        Set<String> expectedCodes = latestApprovedMappings.stream()
                .map(RoleOnetMapping::onetSocCode)
                .collect(Collectors.toSet());
        Set<String> responseCodes = approvedMappings.stream()
                .map(RoleOnetMapping::onetSocCode)
                .collect(Collectors.toSet());

        if (approvedMappings.isEmpty() || !expectedCodes.equals(responseCodes)) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "The approved role mappings do not match the O*NET dataset "
                            + "version used for ranking. Synchronize the reference "
                            + "catalogue and mapping review before retrying."
            );
        }

        Map<String, List<RoleOnetMapping>> mappingsByOccupationCode =
                new HashMap<>();
        Map<String, Set<String>> roleTitlesByOccupationCode = new HashMap<>();

        for (RoleOnetMapping mapping : approvedMappings) {
            roleTitlesByOccupationCode
                    .computeIfAbsent(
                            mapping.onetSocCode(),
                            ignored -> new HashSet<>()
                    )
                    .add(mapping.roleTitle());
            mappingsByOccupationCode
                    .computeIfAbsent(
                            mapping.onetSocCode(),
                            ignored -> new ArrayList<>()
                    )
                    .add(mapping);
        }

        Object rawSuggestions = aiResponse.get("suggestions");
        if (!(rawSuggestions instanceof List<?> rankedOccupations)) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_GATEWAY,
                    "The role intelligence service returned an invalid suggestions list."
            );
        }

        List<AiScoredRole> scoredRoles = new ArrayList<>();
        Set<Long> includedRoleIds = new HashSet<>();

        for (Object item : rankedOccupations) {
            if (!(item instanceof Map<?, ?> occupation)) {
                continue;
            }

            Object codeValue = occupation.get("onet_soc_code");
            String onetSocCode = codeValue == null
                    ? ""
                    : codeValue.toString();

            List<RoleOnetMapping> matchingMappings =
                    mappingsByOccupationCode.getOrDefault(
                            onetSocCode,
                            List.of()
                    );

            Object onetTitleValue = occupation.get("role_title");
            if (onetTitleValue == null) {
                onetTitleValue = occupation.get("occupation_title");
            }
            String onetOccupationTitle = onetTitleValue == null
                    ? ""
                    : onetTitleValue.toString();

            if (matchingMappings.isEmpty()) {
                continue;
            }

            double profileSkillOverlapPercent = readNumeric(
                    occupation.containsKey("profile_skill_overlap_percent")
                            ? occupation.get("profile_skill_overlap_percent")
                            : occupation.get("profile_alignment_percent")
            );
            double normalizedScore = Math.max(
                    0.0,
                    Math.min(1.0, profileSkillOverlapPercent / 100.0)
            );

            double technicalCoveragePercent = readNumeric(
                    occupation.get("technology_coverage_percent")
            );
            double essentialCoveragePercent = readNumeric(
                    occupation.get("essential_coverage_percent")
            );
            int matchedInputSkillCount = (int) readNumeric(
                    occupation.get("confirmed_matched_input_skill_count")
            );
            int inputSkillCount = (int) readNumeric(
                    occupation.get("input_skill_count")
            );

            List<String> matchedSkills = readNestedStringsByProvisional(
                    occupation.get("matched_skills"),
                    false
            );
            List<String> provisionalMatchedSkills = readNestedStringsByProvisional(
                    occupation.get("matched_skills"),
                    true
            );
            List<String> missingTechnicalSkills = readSkillNames(
                    occupation.get("missing_technical_skills")
            );
            List<String> missingEssentialSkills = readSkillNames(
                    occupation.get("missing_essential_skills")
            );

            for (RoleOnetMapping mapping : matchingMappings) {
                Role role = roleRepository
                        .findByTitleIgnoreCase(mapping.roleTitle())
                        .orElse(null);

                if (role == null || !includedRoleIds.add(role.getId())) {
                    continue;
                }

                scoredRoles.add(
                        new AiScoredRole(
                                role,
                                normalizedScore,
                                profileSkillOverlapPercent,
                                technicalCoveragePercent,
                                essentialCoveragePercent,
                                matchedInputSkillCount,
                                inputSkillCount,
                                matchedSkills,
                                provisionalMatchedSkills,
                                missingTechnicalSkills,
                                missingEssentialSkills,
                                (int) readNumeric(
                                        occupation.get("missing_technical_skill_count")
                                ),
                                (int) readNumeric(
                                        occupation.get("missing_essential_skill_count")
                                ),
                                onetSocCode,
                                onetOccupationTitle,
                                roleTitlesByOccupationCode
                                        .getOrDefault(onetSocCode, Set.of())
                                        .size()
                        )
                );
            }
        }

        scoredRoles = scoredRoles.stream()
                .sorted(
                        Comparator.comparingDouble(
                                        AiScoredRole::profileSkillOverlapPercent
                                )
                                .reversed()
                                .thenComparing(
                                        Comparator.comparingDouble(
                                                AiScoredRole::technicalCoveragePercent
                                        ).reversed()
                                )
                                .thenComparing(
                                        Comparator.comparingDouble(
                                                AiScoredRole::essentialCoveragePercent
                                        ).reversed()
                                )
                                .thenComparing(
                                        item -> item.role().getTitle()
                                                .toLowerCase(Locale.ROOT)
                                )
                )
                .limit(5)
                .toList();

        if (scoredRoles.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "The O*NET ranker returned occupations, but none have an "
                            + "approved mapping to a THRIVYA career role for dataset "
                            + datasetVersion + "."
            );
        }

        // Persist only after inference and mapping have both succeeded. The
        // replacement runs in a short transaction separate from the AI call.
        List<RoleSuggestion> suggestions = new ArrayList<>();
        List<RoleSuggestionResponse> responses = new ArrayList<>();
        int rank = 1;

        for (AiScoredRole scoredRole : scoredRoles) {
            Role role = scoredRole.role();

            suggestions.add(
                    RoleSuggestion.builder()
                            .profile(profile)
                            .role(role)
                            .relevanceScore(scoredRole.score())
                            .rankNumber(rank)
                            .selected(false)
                            .build()
            );

            responses.add(
                    RoleSuggestionResponse.builder()
                            .roleId(role.getId())
                            .title(role.getTitle())
                            .description(role.getDescription())
                            .relevanceScore(scoredRole.score())
                            .rankNumber(rank)
                            .selected(false)
                            .matchedSkills(scoredRole.matchedSkills())
                            .provisionalMatchedSkills(
                                    scoredRole.provisionalMatchedSkills()
                            )
                            .missingTechnicalSkills(
                                    scoredRole.missingTechnicalSkills()
                            )
                            .missingEssentialSkills(
                                    scoredRole.missingEssentialSkills()
                            )
                            .missingTechnicalSkillCount(
                                    scoredRole.missingTechnicalSkillCount()
                            )
                            .missingEssentialSkillCount(
                                    scoredRole.missingEssentialSkillCount()
                            )
                            .missingSkills(scoredRole.missingTechnicalSkills())
                            .profileSkillOverlapPercent(
                                    scoredRole.profileSkillOverlapPercent()
                            )
                            // Compatibility alias for older API consumers.
                            .profileAlignmentPercent(
                                    scoredRole.profileSkillOverlapPercent()
                            )
                            .onetSocCode(scoredRole.onetSocCode())
                            .onetOccupationTitle(scoredRole.onetOccupationTitle())
                            .sharedOnetOccupation(
                                    scoredRole.mappedThrivyaRoleCount() > 1
                            )
                            .mappedThrivyaRoleCount(
                                    scoredRole.mappedThrivyaRoleCount()
                            )
                            .technicalCoveragePercent(
                                    scoredRole.technicalCoveragePercent()
                            )
                            .essentialCoveragePercent(
                                    scoredRole.essentialCoveragePercent()
                            )
                            .matchedInputSkillCount(
                                    scoredRole.matchedInputSkillCount()
                            )
                            .inputSkillCount(scoredRole.inputSkillCount())
                            .rankingMethod(rankingMethod)
                            .datasetVersion(datasetVersion)
                            .scoreExplanation(scoreExplanation)
                            .build()
            );
            rank++;
        }

        roleSuggestionPersistenceService.replaceSuggestions(
                profile.getId(),
                suggestions
        );

        // Persist one provenance record for this complete ranked recommendation
        // set. The same prediction ID is returned with each ranked item.
        String rankedRoleLabels = scoredRoles.stream()
                .map(item -> item.role().getTitle())
                .collect(Collectors.joining(" | "));
        String inputDescriptor = "skills="
                + userSkillNames.stream()
                .map(String::trim)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .sorted()
                .collect(Collectors.joining("|"))
                + ";onetSocCodes=" + approvedOnetCodes.stream().sorted()
                .collect(Collectors.joining("|"));
        String predictionId = aiPredictionRecordService.record(
                user,
                "role_recommendation",
                "onet_weighted_role_ranker",
                datasetVersion + ":" + rankingMethod,
                "O*NET",
                rankedRoleLabels,
                "role-ranker|" + datasetVersion + "|" + rankingMethod
                        + "|" + String.join("|", approvedOnetCodes.stream().sorted().toList()),
                inputDescriptor
        );
        responses.forEach(response -> response.setPredictionId(predictionId));

        return responses;
    }

    /**
     * Searches career roles using the desired role
     * entered by the student.
     */
    @Transactional
    public List<RoleSuggestionResponse> searchDesiredRole(
            String email,
            String desiredRole
    ) {
        if (desiredRole == null
                || desiredRole.isBlank()) {
            throw new IllegalArgumentException(
                    "Desired role cannot be empty"
            );
        }

        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserId(user.getId())
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Set up your career profile first"
                                ));

        String cleanedDesiredRole =
                desiredRole.trim();

        profile.setDesiredRole(cleanedDesiredRole);
        profileRepository.save(profile);

        String desiredRoleLower =
                cleanedDesiredRole.toLowerCase(Locale.ROOT);

        List<Role> roles =
                roleRepository.findAll();

        List<ScoredRole> scoredRoles =
                roles.stream()
                        .map(role -> {
                            String roleTitle =
                                    role.getTitle()
                                            .toLowerCase(Locale.ROOT);

                            double score =
                                    calculateTextSimilarity(
                                            desiredRoleLower,
                                            roleTitle
                                    );

                            return new ScoredRole(
                                    role,
                                    score
                            );
                        })
                        .filter(scoredRole ->
                                scoredRole.score() > 0.0
                        )
                        .sorted(
                                Comparator
                                        .comparing(
                                                ScoredRole::score
                                        )
                                        .reversed()
                                        .thenComparing(
                                                scoredRole ->
                                                        scoredRole
                                                                .role()
                                                                .getTitle()
                                                                .toLowerCase(
                                                                        Locale.ROOT
                                                                )
                                        )
                        )
                        .limit(5)
                        .toList();

        suggestionRepository.deleteAllByProfileId(
                profile.getId()
        );

        List<RoleSuggestion> suggestions =
                new ArrayList<>();

        List<RoleSuggestionResponse> responses =
                new ArrayList<>();

        int rank = 1;

        for (ScoredRole scoredRole : scoredRoles) {
            Role role = scoredRole.role();

            RoleSuggestion suggestion =
                    RoleSuggestion.builder()
                            .profile(profile)
                            .role(role)
                            .relevanceScore(
                                    scoredRole.score()
                            )
                            .rankNumber(rank)
                            .selected(false)
                            .build();

            suggestions.add(suggestion);

            responses.add(
                    buildRoleSuggestionResponse(
                            role,
                            scoredRole.score(),
                            rank,
                            false
                    )
            );

            rank++;
        }

        suggestionRepository.saveAll(suggestions);

        return responses;
    }

    /**
     * Stores the selected role for the student's profile.
     */
    @Transactional
    public SelectedRoleResponse selectRole(
            String email,
            Long roleId
    ) {
        if (roleId == null) {
            throw new IllegalArgumentException(
                    "Role ID is required"
            );
        }

        User user = getUser(email);

        CareerProfile profile =
                profileRepository.findByUserId(user.getId())
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Set up your career profile first"
                                ));

        Role selectedRole =
                roleRepository.findById(roleId)
                        .orElseThrow(() ->
                                new IllegalArgumentException(
                                        "Career role not found"
                                ));

        profile.setSelectedRole(selectedRole);
        profileRepository.save(profile);

        List<RoleSuggestion> suggestions =
                suggestionRepository
                        .findAllByProfileIdOrderByRankNumberAsc(
                                profile.getId()
                        );

        suggestions.forEach(suggestion -> {
            Role suggestionRole =
                    suggestion.getRole();

            suggestion.setSelected(
                    suggestionRole != null
                            && suggestionRole.getId()
                            .equals(selectedRole.getId())
            );
        });

        suggestionRepository.saveAll(suggestions);

        // Role-specific gap analysis must reflect the newly selected role.
        skillGapService.recalculateForCurrentRole(email);

        return SelectedRoleResponse.builder()
                .profileId(profile.getId())
                .roleId(selectedRole.getId())
                .roleTitle(selectedRole.getTitle())
                .message(
                        "Career role selected successfully"
                )
                .build();
    }

    /**
     * Calculates a simple explainable skill-based score.
     *
     * This is a rule-based baseline for the MVP.
     * Later it can be replaced by embeddings or FastAPI.
     */
    private ScoredRole scoreRole(
            Role role,
            Set<String> userSkillNames
    ) {
        String title =
                role.getTitle()
                        .toLowerCase(Locale.ROOT);

        double score = 0.0;

        String simplifiedTitle =
                title
                        .replace("developer", "")
                        .replace("engineer", "")
                        .trim();

        for (String skill : userSkillNames) {
            if (title.contains(skill)) {
                score += 0.40;
            }

            if (!simplifiedTitle.isBlank()
                    && skill.contains(simplifiedTitle)) {
                score += 0.40;
            }
        }

        if (title.contains("java")
                && userSkillNames.contains("java")) {
            score += 0.30;
        }

        if (title.contains("spring")
                && userSkillNames.contains("spring boot")) {
            score += 0.30;
        }

        if (title.contains("backend")
                && userSkillNames.contains("rest api")) {
            score += 0.20;
        }

        if (title.contains("full stack")
                && userSkillNames.contains("react")) {
            score += 0.20;
        }

        if (title.contains("frontend")
                && userSkillNames.contains("react")) {
            score += 0.30;
        }

        if (title.contains("data analyst")
                && userSkillNames.contains("sql")) {
            score += 0.30;
        }

        if (title.contains("machine learning")
                && userSkillNames.contains(
                "machine learning"
        )) {
            score += 0.30;
        }

        if (title.contains("devops")
                && userSkillNames.contains("docker")) {
            score += 0.30;
        }

        return new ScoredRole(
                role,
                Math.min(score, 1.0)
        );
    }

    /**
     * Calculates similarity between the student's desired
     * role text and a stored career role title.
     */
    private double calculateTextSimilarity(
            String input,
            String roleTitle
    ) {
        if (roleTitle.equals(input)) {
            return 1.0;
        }

        if (roleTitle.contains(input)
                || input.contains(roleTitle)) {
            return 0.85;
        }

        Set<String> inputWords =
                Arrays.stream(input.split("\\s+"))
                        .filter(word -> !word.isBlank())
                        .collect(Collectors.toSet());

        Set<String> roleWords =
                Arrays.stream(roleTitle.split("\\s+"))
                        .filter(word -> !word.isBlank())
                        .collect(Collectors.toSet());

        if (inputWords.isEmpty()
                || roleWords.isEmpty()) {
            return 0.0;
        }

        Set<String> intersection =
                new HashSet<>(inputWords);

        intersection.retainAll(roleWords);

        if (intersection.isEmpty()) {
            return 0.0;
        }

        Set<String> union =
                new HashSet<>(inputWords);

        union.addAll(roleWords);

        return (double) intersection.size()
                / union.size();
    }

    private RoleSuggestionResponse
    buildRoleSuggestionResponse(
            Role role,
            double score,
            int rank,
            boolean selected
    ) {
        return RoleSuggestionResponse.builder()
                .roleId(role.getId())
                .title(role.getTitle())
                .description(role.getDescription())
                .relevanceScore(score)
                .rankNumber(rank)
                .selected(selected)
                .build();
    }

    private User getUser(String email) {
        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Authenticated user not found"
                        ));
    }


    private double readNumeric(Object value) {
        if (value instanceof Number number) {
            return number.doubleValue();
        }
        return 0.0;
    }

    private List<String> readNestedStringsByProvisional(
            Object rawItems,
            boolean provisional
    ) {
        if (!(rawItems instanceof List<?> items)) {
            return List.of();
        }

        return items.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .filter(item ->
                        Boolean.valueOf(provisional).equals(
                                item.get("is_provisional_match")
                        )
                )
                .map(item -> item.get("provided_skill"))
                .filter(value -> value instanceof String)
                .map(String.class::cast)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
    }

    private List<String> readSkillNames(Object rawItems) {
        if (!(rawItems instanceof List<?> items)) {
            return List.of();
        }

        return items.stream()
                .filter(Map.class::isInstance)
                .map(Map.class::cast)
                .map(item -> item.get("skill"))
                .filter(value -> value instanceof String)
                .map(String.class::cast)
                .filter(value -> !value.isBlank())
                .distinct()
                .toList();
    }

    private record AiScoredRole(
            Role role,
            double score,
            double profileSkillOverlapPercent,
            double technicalCoveragePercent,
            double essentialCoveragePercent,
            int matchedInputSkillCount,
            int inputSkillCount,
            List<String> matchedSkills,
            List<String> provisionalMatchedSkills,
            List<String> missingTechnicalSkills,
            List<String> missingEssentialSkills,
            int missingTechnicalSkillCount,
            int missingEssentialSkillCount,
            String onetSocCode,
            String onetOccupationTitle,
            int mappedThrivyaRoleCount
    ) {
    }

    private record ScoredRole(
            Role role,
            double score
    ) {
    }
}