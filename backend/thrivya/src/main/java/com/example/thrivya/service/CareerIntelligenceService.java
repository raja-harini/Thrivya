package com.example.thrivya.service;

import com.example.thrivya.dto.response.CareerContextResponse;
import com.example.thrivya.dto.response.CareerIntelligenceProfileResponse;
import com.example.thrivya.dto.response.CareerSkillResponse;
import com.example.thrivya.dto.response.EvidenceDetailResponse;
import com.example.thrivya.dto.response.ProfileShareResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static com.example.thrivya.service.EvidenceAccessService.error;

@Service
@RequiredArgsConstructor
public class CareerIntelligenceService {

    private final CareerProfileRepository profileRepository;
    private final RoleSkillRepository roleSkillRepository;
    private final SkillClaimRepository claimRepository;
    private final EvidenceArtifactRepository artifactRepository;
    private final EvidenceReviewRepository reviewRepository;
    private final EvidenceAccessService access;
    private final ProfileShareService shareService;

    private final ProfileSkillRepository profileSkillRepository;
    private final StudentProjectRepository studentProjectRepository;
    private final SkillProgressUpdateRepository progressRepository;
    private final SkillGapRepository skillGapRepository;
    private final ClaimProvenanceOwnershipService provenanceOwnershipService;

    /**
     * Builds the student's career profile and includes saved profile context.
     * Context data is informational and does not count as reviewed evidence.
     */
    @Transactional(readOnly = true)
    public CareerIntelligenceProfileResponse getMyProfile(String email) {

        User student = access.requireActor(email, "STUDENT");

        CareerIntelligenceProfileResponse response =
                buildProfile(student, true, true, null);

        response.setContext(buildContext(student));

        return response;
    }

    @Transactional
    public CareerIntelligenceProfileResponse getRecruiterProfile(
            String email,
            Long studentId,
            Long jobId
    ) {

        User recruiter = access.requireActor(email, "RECRUITER");

        ProfileShareGrant grant = shareService.requireActiveGrant(recruiter, studentId, jobId);

        if (!grant.isShareSkillClaims()) {
            throw error(
                    HttpStatus.FORBIDDEN,
                    "Skill-claim sharing is not permitted"
            );
        }

        User student = access.requireStudent(studentId);

        CareerIntelligenceProfileResponse response =
                buildProfile(
                        student,
                        grant.isShareEvidenceArtifacts(),
                        grant.isShareReviewResults(),
                        access.toShareResponse(grant)
                );

        access.audit(
                recruiter,
                "PROFILE_SHARE_GRANT",
                grant.getId(),
                "RECRUITER_PROFILE_VIEWED",
                "Recruiter viewed the permitted career profile."
        );

        return response;
    }

    @Transactional
    public EvidenceDetailResponse getRecruiterEvidence(
            String email,
            Long studentId,
            Long artifactId,
            Long jobId
    ) {

        User recruiter = access.requireActor(email, "RECRUITER");

        ProfileShareGrant grant = shareService.requireActiveGrant(recruiter, studentId, jobId);

        if (!grant.isShareSkillClaims()
                || !grant.isShareEvidenceArtifacts()) {

            throw error(
                    HttpStatus.FORBIDDEN,
                    "Evidence-artifact sharing is not permitted"
            );
        }

        EvidenceArtifact artifact =
                artifactRepository
                        .findByIdAndClaim_User_Id(
                                artifactId,
                                studentId
                        )
                        .orElseThrow(() ->
                                error(
                                        HttpStatus.NOT_FOUND,
                                        "Artifact not found"
                                )
                        );

        boolean claimWasReplaced =
                claimRepository.existsBySupersedesClaim_Id(
                        artifact.getClaim().getId()
                );

        boolean artifactWasReplaced =
                artifactRepository.existsBySupersedesArtifact_Id(
                        artifactId
                );

        if (claimWasReplaced || artifactWasReplaced) {
            throw error(
                    HttpStatus.NOT_FOUND,
                    "Artifact is not part of the current shared profile"
            );
        }

        EvidenceDetailResponse response =
                access.toEvidenceDetail(
                        artifact,
                        grant.isShareReviewResults()
                );

        access.audit(
                recruiter,
                "EVIDENCE_ARTIFACT",
                artifactId,
                "RECRUITER_EVIDENCE_VIEWED",
                "Recruiter viewed a permitted evidence reference."
        );

        return response;
    }


    @Transactional
    public CareerIntelligenceProfileResponse getRecruiterSharedProfile(
            String email, Long shareId, Long jobId) {
        User recruiter = access.requireActor(email, "RECRUITER");
        ProfileShareGrant grant = shareService.requireActiveGrantById(recruiter, shareId, jobId);
        if (!grant.isShareSkillClaims()) {
            throw error(HttpStatus.FORBIDDEN, "Skill-claim sharing is not permitted");
        }
        User student = access.requireStudent(grant.getStudent().getId());
        CareerIntelligenceProfileResponse response = buildProfile(student,
                grant.isShareEvidenceArtifacts(), grant.isShareReviewResults(), access.toShareResponse(grant));
        access.audit(recruiter, "PROFILE_SHARE_GRANT", grant.getId(), "RECRUITER_PROFILE_VIEWED",
                "Recruiter viewed the permitted profile through its share reference.");
        return response;
    }

    @Transactional
    public EvidenceDetailResponse getRecruiterSharedEvidence(
            String email, Long shareId, Long artifactId, Long jobId) {
        User recruiter = access.requireActor(email, "RECRUITER");
        ProfileShareGrant grant = shareService.requireActiveGrantById(recruiter, shareId, jobId);
        if (!grant.isShareSkillClaims() || !grant.isShareEvidenceArtifacts()) {
            throw error(HttpStatus.FORBIDDEN, "Evidence-artifact sharing is not permitted");
        }
        Long studentId = grant.getStudent().getId();
        EvidenceArtifact artifact = artifactRepository.findByIdAndClaim_User_Id(artifactId, studentId)
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Artifact not found"));
        boolean claimWasReplaced = claimRepository.existsBySupersedesClaim_Id(artifact.getClaim().getId());
        boolean artifactWasReplaced = artifactRepository.existsBySupersedesArtifact_Id(artifactId);
        if (claimWasReplaced || artifactWasReplaced) {
            throw error(HttpStatus.NOT_FOUND, "Artifact is not part of the current shared profile");
        }
        EvidenceDetailResponse response = access.toEvidenceDetail(artifact, grant.isShareReviewResults());
        access.audit(recruiter, "EVIDENCE_ARTIFACT", artifactId, "RECRUITER_EVIDENCE_VIEWED",
                "Recruiter viewed a permitted evidence reference through its share reference.");
        return response;
    }

    /**
     * Builds role coverage from current claims and their scoped evidence reviews.
     * Profile import counts and self-reported context are not evidence coverage.
     */
    private CareerIntelligenceProfileResponse buildProfile(
            User student,
            boolean includeArtifacts,
            boolean includeReviews,
            ProfileShareResponse sharing
    ) {

        CareerProfile profile =
                profileRepository
                        .findByUserId(student.getId())
                        .orElseThrow(() ->
                                error(
                                        HttpStatus.NOT_FOUND,
                                        "Career profile not found"
                                )
                        );

        List<RoleSkill> requirements =
                profile.getSelectedRole() == null
                        ? List.of()
                        : roleSkillRepository.findAllByRoleId(
                        profile.getSelectedRole().getId()
                );

        Map<Long, RoleSkill> requiredBySkill =
                new LinkedHashMap<>();

        requirements.stream()
                .sorted(
                        Comparator.comparing(
                                RoleSkill::getPriorityLevel,
                                Comparator.nullsLast(
                                        Comparator.naturalOrder()
                                )
                        )
                )
                .forEach(requirement ->
                        requiredBySkill.putIfAbsent(
                                requirement.getSkill().getId(),
                                requirement
                        )
                );

        List<SkillClaim> allClaims =
                claimRepository
                        .findAllByUser_IdOrderByCreatedAtDescIdDesc(
                                student.getId()
                        );

        Set<Long> replacedClaimIds =
                allClaims.stream()
                        .filter(claim ->
                                claim.getSupersedesClaim() != null
                        )
                        .map(claim ->
                                claim.getSupersedesClaim().getId()
                        )
                        .collect(Collectors.toSet());

        /*
         * Keep claims that have not been superseded.
         *
         * Suppress repeated imports only when they identify the same source
         * record: same skill, source type, and source record ID. Claims
         * without a source record ID (such as manual claims) are retained
         * because they cannot safely be identified as duplicate source rows.
         *
         * allClaims is ordered newest-first, so the newest duplicate remains.
         * This affects only the profile response; it does not delete rows.
         * Never deduplicate by skill name alone: a student may have valid
         * claims for the same skill from a resume, project, and manual entry.
         */
        Set<String> seenSourceRecordKeys = new HashSet<>();

        List<SkillClaim> currentClaims =
                allClaims.stream()
                        .filter(claim ->
                                !replacedClaimIds.contains(
                                        claim.getId()
                                )
                        )
                        .filter(claim -> {
                            Long sourceRecordId =
                                    claim.getSourceRecordId();

                            if (sourceRecordId == null
                                    || claim.getSourceType() == null) {
                                return true;
                            }

                            String sourceRecordKey =
                                    claim.getSkill().getId()
                                            + "::"
                                            + claim.getSourceType()
                                            + "::"
                                            + sourceRecordId;

                            return seenSourceRecordKeys.add(
                                    sourceRecordKey
                            );
                        })
                        .toList();

        List<EvidenceArtifact> allArtifacts =
                artifactRepository
                        .findAllByClaim_User_IdOrderBySubmittedAtDescIdDesc(
                                student.getId()
                        );

        Set<Long> replacedArtifactIds =
                allArtifacts.stream()
                        .filter(artifact ->
                                artifact.getSupersedesArtifact() != null
                        )
                        .map(artifact ->
                                artifact.getSupersedesArtifact().getId()
                        )
                        .collect(Collectors.toSet());

        Map<Long, List<EvidenceArtifact>> artifactsByClaim =
                allArtifacts.stream()
                        .filter(artifact ->
                                !replacedArtifactIds.contains(
                                        artifact.getId()
                                )
                        )
                        .collect(
                                Collectors.groupingBy(
                                        artifact ->
                                                artifact.getClaim().getId()
                                )
                        );

        List<CareerSkillResponse> strengths =
                new ArrayList<>();

        List<CareerSkillResponse> developing =
                new ArrayList<>();

        List<CareerSkillResponse> additional =
                new ArrayList<>();

        List<CareerSkillResponse> claimCards =
                new ArrayList<>();

        boolean recruiterView = sharing != null;

        for (SkillClaim claim : currentClaims) {

            RoleSkill requirement =
                    requiredBySkill.get(
                            claim.getSkill().getId()
                    );

            List<EvidenceArtifact> claimArtifacts =
                    artifactsByClaim.getOrDefault(
                            claim.getId(),
                            List.of()
                    );

            CareerSkillResponse card =
                    buildClaimCard(
                            claim,
                            claimArtifacts,
                            requirement,
                            includeArtifacts,
                            includeReviews,
                            recruiterView
                    );

            claimCards.add(card);

            if (requirement == null) {

                card.setCategory("ADDITIONAL");
                additional.add(card);

            } else if ("SUPPORTED".equals(
                    card.getEvidenceStatus()
            )) {

                card.setCategory("STRENGTH");
                strengths.add(card);

            } else {

                card.setCategory("DEVELOPING");
                developing.add(card);
            }
        }

        List<CareerSkillResponse> gaps =
                new ArrayList<>();

        int supportedRequirements = 0;
        int partialRequirements = 0;

        for (RoleSkill requirement : requiredBySkill.values()) {

            Long skillId = requirement.getSkill().getId();

            List<CareerSkillResponse> relevant =
                    claimCards.stream()
                            .filter(card ->
                                    skillId.equals(card.getSkillId())
                            )
                            .toList();

            boolean supported =
                    relevant.stream()
                            .anyMatch(card ->
                                    "SUPPORTED".equals(
                                            card.getEvidenceStatus()
                                    )
                            );

            boolean partial =
                    !supported
                            && relevant.stream()
                            .anyMatch(card ->
                                    "PARTIALLY_SUPPORTED".equals(
                                            card.getEvidenceStatus()
                                    )
                            );

            if (supported) {
                supportedRequirements++;
                continue;
            }

            if (partial) {
                partialRequirements++;
            }

            String gapStatus;

            if (!includeReviews) {

                gapStatus = "REVIEW_RESULTS_NOT_SHARED";

            } else if (partial) {

                gapStatus = "PARTIALLY_SUPPORTED";

            } else if (relevant.isEmpty()) {

                gapStatus = "NO_CLAIM_SUBMITTED";

            } else {

                gapStatus = "CLAIMED_AWAITING_SUPPORT";
            }

            String gapExplanation;

            if (!includeReviews) {

                gapExplanation =
                        "Evidence coverage cannot be determined from this sharing scope.";

            } else if (relevant.isEmpty()) {

                gapExplanation =
                        "No skill claim has been submitted for this role requirement. This does not prove the skill is absent.";

            } else {

                gapExplanation =
                        "A self-reported claim exists but no scoped review supports it yet.";
            }

            gaps.add(
                    CareerSkillResponse.builder()
                            .skillId(skillId)
                            .skillName(
                                    requirement.getSkill()
                                            .getCanonicalName()
                            )
                            .requiredForSelectedRole(true)
                            .rolePriority(
                                    requirement.getPriorityLevel()
                            )
                            .category("ROLE_EVIDENCE_GAP")
                            .evidenceStatus(gapStatus)
                            .evidenceStatusExplanation(
                                    gapExplanation
                            )
                            .knowledgeDepthStatus(
                                    "NOT_ASSESSED"
                            )
                            .build()
            );
        }

        if (!includeReviews) {
            gaps.clear();
        }

        int total = requiredBySkill.size();

        Double coverage = null;

        if (includeReviews && total > 0) {
            coverage =
                    Math.round(
                            supportedRequirements * 10000.0 / total
                    ) / 100.0;
        }

        return CareerIntelligenceProfileResponse.builder()
                .studentId(student.getId())
                .studentName(student.getUserName())
                .careerProfileId(profile.getId())
                .selectedRoleId(
                        profile.getSelectedRole() == null
                                ? null
                                : profile.getSelectedRole().getId()
                )
                .selectedRoleTitle(
                        profile.getSelectedRole() == null
                                ? null
                                : profile.getSelectedRole().getTitle()
                )
                .generatedAt(Instant.now())
                .profileBasis(
                        includeReviews
                                ? "Student claims, submitted artifacts, and scoped reviews by currently approved assigned reviewers."
                                : "Student claims; review results are not shared."
                )
                .totalRoleRequirements(total)
                .requirementsWithSupportedEvidence(
                        includeReviews
                                ? supportedRequirements
                                : null
                )
                .requirementsWithPartialEvidence(
                        includeReviews
                                ? partialRequirements
                                : null
                )
                .requirementsWithoutSupportedEvidence(
                        includeReviews
                                ? total - supportedRequirements
                                : null
                )
                .reviewedEvidenceCoveragePercentage(
                        coverage
                )
                .coverageExplanation(
                        "Counts unique role skills with at least one current claim supported within its reviewed scope. Partial requirements are included among requirements without full support. This is not proficiency, employability, or proof of mastery."
                )
                .strengths(strengths)
                .developing(developing)
                .roleEvidenceGaps(gaps)
                .additionalSkills(additional)
                .limitations(
                        List.of(
                                "Reviewed support applies only to the recorded claim scope.",
                                "Knowledge depth has not been assessed by this module.",
                                "Missing reviewed evidence does not establish that a skill is absent.",
                                "Self-reported learning progress is not independent verification.",
                                "ATS scores and extraction confidence are not used as competence proof."
                        )
                )
                .sharing(sharing)
                .build();
    }

    private CareerSkillResponse buildClaimCard(
            SkillClaim claim,
            List<EvidenceArtifact> artifacts,
            RoleSkill requirement,
            boolean includeArtifacts,
            boolean includeReviews,
            boolean recruiterView
    ) {

        List<EvidenceReview> reviews =
                includeReviews
                        ? artifacts.stream()
                        .flatMap(artifact ->
                                access.effectiveReviews(artifact)
                                        .stream()
                        )
                        .toList()
                        : List.of();

        String status;

        if (!includeReviews || artifacts.isEmpty()) {

            status = "SELF_REPORTED";

        } else {

            status = access.classifyReviews(reviews);
        }

        String supportedScope =
                includeReviews
                        ? reviews.stream()
                        .filter(review ->
                                review.getOutcome()
                                        == EvidenceReviewOutcome.SUPPORTED
                                        || review.getOutcome()
                                        == EvidenceReviewOutcome.PARTIALLY_SUPPORTED
                        )
                        .map(EvidenceReview::getSupportedScope)
                        .filter(Objects::nonNull)
                        .filter(scope -> !scope.isBlank())
                        .distinct()
                        .collect(Collectors.joining("\n"))
                        : null;

        String reviewLimitations =
                includeReviews
                        ? reviews.stream()
                        .map(EvidenceReview::getLimitations)
                        .filter(Objects::nonNull)
                        .filter(limitation ->
                                !limitation.isBlank()
                        )
                        .distinct()
                        .collect(Collectors.joining("\n"))
                        : null;

        Instant latestReview =
                reviews.stream()
                        .map(EvidenceReview::getReviewedAt)
                        .filter(Objects::nonNull)
                        .max(Comparator.naturalOrder())
                        .orElse(null);

        long reviewedArtifacts =
                reviews.stream()
                        .map(review ->
                                review.getArtifact().getId()
                        )
                        .distinct()
                        .count();

        long supportedArtifacts =
                includeReviews
                        ? artifacts.stream()
                        .filter(artifact -> {

                            List<EvidenceReview> artifactReviews =
                                    reviews.stream()
                                            .filter(review ->
                                                    review.getArtifact()
                                                            .getId()
                                                            .equals(
                                                                    artifact.getId()
                                                            )
                                            )
                                            .toList();

                            return "SUPPORTED".equals(
                                    access.classifyReviews(
                                            artifactReviews
                                    )
                            );
                        })
                        .count()
                        : 0;

        List<String> verifiedProvenance =
                provenanceOwnershipService.getOwnedProvenanceLines(
                        claim.getUser(), claim
                );
        boolean primarySourceOwned =
                provenanceOwnershipService.isOwnedPrimarySource(
                        claim.getUser(), claim
                );

        return CareerSkillResponse.builder()
                .skillId(claim.getSkill().getId())
                .skillName(
                        claim.getSkill().getCanonicalName()
                )
                .claimId(claim.getId())
                .claimText(claim.getClaimText())
                .sourceProvenance(
                        verifiedProvenance.isEmpty()
                                ? null
                                : String.join("\n", verifiedProvenance)
                )
                .claimSourceType(primarySourceOwned ? claim.getSourceType() : null)
                .claimSources(
                        provenanceOwnershipService.getSourceTypes(
                                verifiedProvenance, claim.getSourceType(), primarySourceOwned
                        )
                )
                .claimSourceRecordId(
                        !recruiterView && primarySourceOwned
                                ? claim.getSourceRecordId()
                                : null
                )
                .claimCreatedAt(claim.getCreatedAt())
                .requiredForSelectedRole(
                        requirement != null
                )
                .rolePriority(
                        requirement == null
                                ? null
                                : requirement.getPriorityLevel()
                )
                .evidenceStatus(status)
                .evidenceStatusExplanation(
                        includeReviews
                                ? "Support is scoped to this claim and its reviewed artifacts."
                                : "Review results are not included; this remains a student claim in this view."
                )
                .knowledgeDepthStatus(
                        "NOT_ASSESSED"
                )
                .knowledgeDepthExplanation(
                        "A recruiter may assess technical depth separately."
                )
                .submittedArtifactCount(
                        includeArtifacts
                                ? artifacts.size()
                                : null
                )
                .reviewedArtifactCount(
                        includeReviews
                                ? (int) reviewedArtifacts
                                : null
                )
                .supportedArtifactCount(
                        includeReviews
                                ? (int) supportedArtifacts
                                : null
                )
                .latestReviewedAt(
                        includeReviews
                                ? latestReview
                                : null
                )
                .supportedScope(supportedScope)
                .limitations(reviewLimitations)
                .artifactIds(
                        includeArtifacts
                                ? artifacts.stream()
                                .map(EvidenceArtifact::getId)
                                .toList()
                                : List.of()
                )
                .reviewIds(
                        includeReviews
                                ? reviews.stream()
                                .map(EvidenceReview::getId)
                                .toList()
                                : List.of()
                )
                .build();
    }

    /**
     * Maps the student's saved profile skills, projects, learning progress,
     * and latest role-gap analysis into the context response.
     */
    private ProjectEvidenceSummary projectEvidenceSummary(
            User student,
            StudentProject project
    ) {
        List<SkillClaim> projectClaims = claimRepository
                .findAllByUser_IdAndSourceTypeAndSourceRecordIdOrderByCreatedAtDescIdDesc(
                        student.getId(),
                        "STUDENT_PROJECT",
                        project.getId()
                );

        if (projectClaims.isEmpty()) {
            return new ProjectEvidenceSummary(0, 0, 0);
        }

        List<Long> claimIds = projectClaims.stream()
                .map(SkillClaim::getId)
                .toList();

        List<EvidenceArtifact> artifacts = artifactRepository
                .findAllByClaim_IdInOrderBySubmittedAtDescIdDesc(claimIds)
                .stream()
                .filter(artifact ->
                        !artifactRepository.existsBySupersedesArtifact_Id(
                                artifact.getId()
                        )
                )
                .toList();

        int reviewed = 0;
        int supported = 0;

        for (EvidenceArtifact artifact : artifacts) {
            EvidenceReview latest = reviewRepository
                    .findFirstByArtifact_IdOrderByReviewedAtDescIdDesc(
                            artifact.getId()
                    )
                    .orElse(null);

            if (latest != null) {
                reviewed++;
                if (latest.getOutcome() == EvidenceReviewOutcome.SUPPORTED) {
                    supported++;
                }
            }
        }

        return new ProjectEvidenceSummary(
                artifacts.size(),
                reviewed,
                supported
        );
    }

    private record ProjectEvidenceSummary(
            int artifactCount,
            int reviewedCount,
            int supportedCount
    ) {}


    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private boolean hasStudentProvidedProjectDescription(
            StudentProject project
    ) {
        String description = project.getStudentDescription();
        if (!hasText(description)) {
            return false;
        }

        String normalized = description.trim()
                .replaceAll("\\s+", " ")
                .toLowerCase(java.util.Locale.ROOT);

        return !normalized.equals(
                "project selected. add your implementation details as you progress."
        );
    }

    private boolean isResumeProfileSkillSource(String source) {
        if (source == null) {
            return false;
        }
        String normalized = source.trim().toUpperCase(java.util.Locale.ROOT);
        return normalized.equals("RESUME_TEXT")
                || normalized.equals("RESUME")
                || normalized.equals("RESUME_DERIVED")
                || normalized.equals("RESUME_UPLOAD");
    }

    private CareerContextResponse buildContext(User student) {

        CareerProfile profile =
                profileRepository
                        .findByUserId(student.getId())
                        .orElse(null);

        if (profile == null) {
            return null;
        }

        List<CareerContextResponse.ContextSkill> skills =
                profileSkillRepository
                        .findAllByProfileId(profile.getId())
                        .stream()
                        .map(item ->
                                CareerContextResponse.ContextSkill
                                        .builder()
                                        .skillName(
                                                item.getSkill()
                                                        .getCanonicalName()
                                        )
                                        .source(item.getSource())
                                        .extractionConfidence(
                                                isResumeProfileSkillSource(
                                                        item.getSource()
                                                )
                                                        ? item.getConfidence()
                                                        : null
                                        )
                                        .evidenceText(
                                                item.getEvidenceText()
                                        )
                                        .build()
                        )
                        .sorted(
                                Comparator.comparing(
                                        CareerContextResponse.ContextSkill::getSkillName,
                                        String.CASE_INSENSITIVE_ORDER
                                )
                        )
                        .toList();

        List<CareerContextResponse.ContextProject> projects =
                studentProjectRepository
                        .findAllByUserIdOrderByCreatedAtDesc(
                                student.getId()
                        )
                        .stream()
                        .map(project -> {
                            ProjectEvidenceSummary evidenceSummary =
                                    projectEvidenceSummary(student, project);
                            return CareerContextResponse.ContextProject
                                    .builder()
                                    .projectId(project.getId())
                                    .title(project.getTitle())
                                    .status(
                                            project.getStatus().name()
                                    )
                                    .sourceType(
                                            project.getSourceType() == null
                                                    ? null
                                                    : project.getSourceType().name()
                                    )
                                    .studentDescription(
                                            hasStudentProvidedProjectDescription(project)
                                                    ? project.getStudentDescription()
                                                    : null
                                    )
                                    .evidenceText(
                                            project.getEvidenceText()
                                    )
                                    .githubUrl(
                                            project.getGithubUrl()
                                    )
                                    .liveDemoUrl(
                                            project.getLiveDemoUrl()
                                    )
                                    .projectDetailsProvided(
                                            hasStudentProvidedProjectDescription(project)
                                    )
                                    .repositoryReferenceProvided(
                                            hasText(project.getGithubUrl())
                                    )
                                    .liveDemoReferenceProvided(
                                            hasText(project.getLiveDemoUrl())
                                    )
                                    .projectEvidenceTextProvided(
                                            hasText(project.getEvidenceText())
                                    )
                                    .formalSkillEvidenceArtifactCount(
                                            evidenceSummary.artifactCount()
                                    )
                                    .reviewedSkillEvidenceArtifactCount(
                                            evidenceSummary.reviewedCount()
                                    )
                                    .supportedSkillEvidenceArtifactCount(
                                            evidenceSummary.supportedCount()
                                    )
                                    .evidenceSubmitted(
                                            hasText(project.getEvidenceText())
                                    )
                                    .startedAt(
                                            project.getStartedAt()
                                    )
                                    .completedAt(
                                            project.getCompletedAt()
                                    )
                                    .build();
                        })
                        .toList();

        List<CareerContextResponse.ContextProgress> progress =
                progressRepository
                        .findAllByUserIdOrderByCreatedAtDesc(
                                student.getId()
                        )
                        .stream()
                        .limit(10)
                        .map(update ->
                                CareerContextResponse.ContextProgress
                                        .builder()
                                        .skillName(
                                                update.getSkill() == null
                                                        ? null
                                                        : update.getSkill()
                                                        .getCanonicalName()
                                        )
                                        .updateText(
                                                update.getUpdateText()
                                        )
                                        .reportedLevel(
                                                update.getReportedLevel()
                                        )
                                        .createdAt(
                                                update.getCreatedAt()
                                        )
                                        .build()
                        )
                        .toList();

        List<CareerContextResponse.ContextGap> gaps =
                List.of();

        if (profile.getSelectedRole() != null) {

            Map<Long, SkillGap> latestBySkill =
                    new LinkedHashMap<>();

            Integer latestAnalysisVersion =
                    skillGapRepository.findLatestAnalysisVersion(
                            profile.getId(),
                            profile.getSelectedRole().getId()
                    );

            List<SkillGap> currentAnalysisGaps =
                    latestAnalysisVersion == null || latestAnalysisVersion <= 0
                            ? List.of()
                            : skillGapRepository
                            .findAllByProfileIdAndRoleIdAndAnalysisVersionOrderByGapPercentageDescPriorityLevelAsc(
                                    profile.getId(),
                                    profile.getSelectedRole().getId(),
                                    latestAnalysisVersion
                            );

            for (SkillGap gap : currentAnalysisGaps) {

                latestBySkill.merge(
                        gap.getSkill().getId(),
                        gap,
                        (first, second) ->
                                second.getCalculatedAt() != null
                                        && first.getCalculatedAt() != null
                                        && second.getCalculatedAt()
                                        .isAfter(
                                                first.getCalculatedAt()
                                        )
                                        ? second
                                        : first
                );
            }

            gaps =
                    latestBySkill.values()
                            .stream()
                            .sorted(
                                    Comparator.comparing(
                                                    SkillGap::getGapPercentage
                                            ).reversed()
                                            .thenComparing(
                                                    SkillGap::getPriorityLevel
                                            )
                            )
                            .map(gap ->
                                    CareerContextResponse.ContextGap
                                            .builder()
                                            .skillName(
                                                    gap.getSkill()
                                                            .getCanonicalName()
                                            )
                                            .priorityLevel(
                                                    gap.getPriorityLevel()
                                            )
                                            .gapPercentage(
                                                    gap.getGapPercentage()
                                            )
                                            .status(
                                                    gap.getStatus()
                                            )
                                            .build()
                            )
                            .toList();
        }

        return CareerContextResponse.builder()
                .profileSkills(skills)
                .projects(projects)
                .progressUpdates(progress)
                .roleRequirementCoverage(gaps)
                .build();
    }
}
