package com.example.thrivya.service;

import com.example.thrivya.dto.request.CreateJobRequest;
import com.example.thrivya.dto.request.JobSkillPreviewRequest;
import com.example.thrivya.dto.response.CandidateMatchResponse;
import com.example.thrivya.dto.response.RecruiterJobResponse;
import com.example.thrivya.dto.response.CandidateMatchResultsResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecruiterService {
    private final EvidenceAccessService access;
    private final AiServiceClient aiServiceClient;
    private final JobDescriptionRepository jobRepository;
    private final ProfileShareGrantRepository shareRepository;
    private final CareerProfileRepository profileRepository;
    private final SkillClaimRepository claimRepository;
    private final EvidenceArtifactRepository artifactRepository;
    private final EvidenceReviewRepository evidenceReviewRepository;
    private final UserRepository userRepository;
    private final InterviewAssignmentRepository assignmentRepository;
    private final InterviewerProfileRepository interviewerProfileRepository;

    /**
     * Preview taxonomy-based skill candidates for a recruiter-owned JD draft.
     * This method does not save the job or extracted candidates.
     */
    public Map<String, Object> previewJobSkills(String email, JobSkillPreviewRequest request) {
        User recruiter = access.requireActor(email, "RECRUITER");
        access.requireApprovedRecruiter(recruiter.getId());

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("title", request.getTitle().trim());
        payload.put("description", request.getDescription().trim());
        return aiServiceClient.previewJobDescriptionSkills(payload);
    }

    @Transactional
    public RecruiterJobResponse createJob(String email, CreateJobRequest request) {
        User recruiter = access.requireActor(email, "RECRUITER");
        access.requireApprovedRecruiter(recruiter.getId());

        List<String> required = clean(request.getRequiredSkills());
        if (required.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Add at least one required skill so candidates can be matched to this JD.");
        }

        if (recruiter.getOrganizationName() == null || !recruiter.getOrganizationName().equalsIgnoreCase(request.getCompanyName().trim())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Job company must match the recruiter's registered company organization");
        }

        JobDescription job = JobDescription.builder()
                .recruiter(recruiter)
                .companyName(request.getCompanyName().trim())
                .title(request.getTitle().trim())
                .description(request.getDescription().trim())
                .requiredSkillsText(String.join(", ", required))
                .preferredSkillsText(String.join(", ", clean(request.getPreferredSkills())))
                .experienceLevel(request.getExperienceLevel() == null ? null : request.getExperienceLevel().trim())
                .status("OPEN")
                .build();
        return RecruiterJobResponse.from(jobRepository.save(job));
    }

    @Transactional(readOnly = true)
    public List<RecruiterJobResponse> getJobs(String email) {
        User recruiter = access.requireActor(email, "RECRUITER");
        access.requireApprovedRecruiter(recruiter.getId());
        return jobRepository.findAllByRecruiter_IdOrderByCreatedAtDesc(recruiter.getId())
                .stream().map(RecruiterJobResponse::from).toList();
    }


    @Transactional(readOnly = true)
    public List<Map<String,Object>> interviewersForJob(String email, Long jobId, String department) {
        User recruiter=access.requireActor(email,"RECRUITER"); access.requireApprovedRecruiter(recruiter.getId());
        JobDescription job=jobRepository.findByIdAndRecruiter_Id(jobId,recruiter.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Job description not found"));
        if (recruiter.getOrganizationName()==null || !recruiter.getOrganizationName().equalsIgnoreCase(job.getCompanyName()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Recruiter organization does not match this job's company");
        // User is the authoritative directory source. InterviewerProfile is an
        // optional role-specific extension (department), not a prerequisite for
        // discovering a valid company interviewer. This also makes older accounts
        // visible while the profile backfill migration is being applied.
        return userRepository.findAllByAccountRoleAndOrganizationNameIgnoreCaseOrderByUserNameAsc(
                        AccountRole.TECH_INTERVIEWER, recruiter.getOrganizationName())
                .stream()
                .map(user -> {
                    InterviewerProfile profile = interviewerProfileRepository.findByUser_Id(user.getId()).orElse(null);
                    String interviewerDepartment = profile == null ? null : profile.getDepartment();
                    return new AbstractMap.SimpleImmutableEntry<>(user, interviewerDepartment);
                })
                .filter(entry -> department == null || department.isBlank()
                        || (entry.getValue() != null && department.equalsIgnoreCase(entry.getValue())))
                .map(entry -> {
                    User user = entry.getKey();
                    Map<String,Object> item = new LinkedHashMap<>();
                    item.put("id", user.getId());
                    item.put("name", user.getUserName());
                    item.put("email", user.getEmail());
                    item.put("organizationName", user.getOrganizationName());
                    item.put("department", entry.getValue());
                    return item;
                }).toList();
    }

    @Transactional
    public Map<String,Object> assignInterviewer(String email, Long jobId, Long shareId, Long interviewerId) {
        User recruiter=access.requireActor(email,"RECRUITER"); access.requireApprovedRecruiter(recruiter.getId());
        JobDescription job=jobRepository.findByIdAndRecruiter_Id(jobId,recruiter.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Job description not found"));
        if (recruiter.getOrganizationName()==null || !recruiter.getOrganizationName().equalsIgnoreCase(job.getCompanyName()))
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Recruiter organization does not match this job's company");
        ProfileShareGrant grant=shareRepository.findByIdAndRecruiter_Id(shareId,recruiter.getId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Active candidate share not found"));
        if(grant.getJobDescription()==null || !jobId.equals(grant.getJobDescription().getId()) || !grant.isActiveAt(Instant.now())) throw new ResponseStatusException(HttpStatus.FORBIDDEN,"Candidate has not actively shared for this job");
        if(interviewerId==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Select an interviewer");
        User interviewer=userRepository.findById(interviewerId).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Interviewer not found"));
        if (interviewer.getAccountRole() != AccountRole.TECH_INTERVIEWER
                || interviewer.getOrganizationName() == null
                || !interviewer.getOrganizationName().equalsIgnoreCase(recruiter.getOrganizationName())
                || !interviewer.getOrganizationName().equalsIgnoreCase(job.getCompanyName())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Interviewer does not belong to this hiring organization");
        }
        // A profile row may be absent for accounts created before role-profile
        // provisioning was introduced. Assignment identity and tenant checks
        // are based on the authoritative users row; department remains optional.
        InterviewAssignment existingAssignment = assignmentRepository
                .findByReviewer_IdAndStudent_Id(interviewerId, grant.getStudent().getId())
                .orElse(null);
        if (existingAssignment != null && existingAssignment.isActive()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "This interviewer is already assigned to the candidate");
        }
        InterviewAssignment saved;
        if (existingAssignment != null) {
            existingAssignment.reactivate(recruiter);
            saved = assignmentRepository.save(existingAssignment);
        } else {
            saved = assignmentRepository.save(InterviewAssignment.builder()
                    .reviewer(interviewer).student(grant.getStudent())
                    .assignedBy(recruiter).active(true).build());
        }
        Map<String,Object> result=new LinkedHashMap<>();result.put("assignmentId",saved.getId());result.put("studentId",grant.getStudent().getId());result.put("interviewerId",interviewer.getId());result.put("interviewerName",interviewer.getUserName());result.put("status","ASSIGNED");return result;
    }

    @Transactional
    public Map<String,Object> revokeInterviewer(String email, Long jobId, Long shareId, Long assignmentId) {
        User recruiter = access.requireActor(email, "RECRUITER");
        access.requireApprovedRecruiter(recruiter.getId());
        jobRepository.findByIdAndRecruiter_Id(jobId, recruiter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Job description not found"));
        ProfileShareGrant grant = shareRepository.findByIdAndRecruiter_Id(shareId, recruiter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidate share not found"));
        if (grant.getJobDescription() == null || !jobId.equals(grant.getJobDescription().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Candidate share does not belong to this job");
        }
        InterviewAssignment assignment = assignmentRepository.findByIdAndAssignedBy_Id(assignmentId, recruiter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Interviewer assignment not found"));
        if (!assignment.getStudent().getId().equals(grant.getStudent().getId())) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Assignment does not belong to this candidate");
        }
        if (assignment.isActive()) {
            assignment.revoke(recruiter);
            assignmentRepository.save(assignment);
        }
        Map<String,Object> result = new LinkedHashMap<>();
        result.put("assignmentId", assignment.getId());
        result.put("studentId", assignment.getStudent().getId());
        result.put("interviewerId", assignment.getReviewer().getId());
        result.put("interviewerName", assignment.getReviewer().getUserName());
        result.put("status", "REVOKED");
        return result;
    }

    private List<Map<String,Object>> activeAssignments(Long studentId, Long recruiterId) {
        return assignmentRepository
                .findAllByStudent_IdAndAssignedBy_IdAndActiveTrueOrderByAssignedAtDesc(studentId, recruiterId)
                .stream().map(assignment -> {
                    Map<String,Object> item = new LinkedHashMap<>();
                    item.put("assignmentId", assignment.getId());
                    item.put("interviewerId", assignment.getReviewer().getId());
                    item.put("interviewerName", assignment.getReviewer().getUserName());
                    item.put("assignedAt", assignment.getAssignedAt());
                    item.put("status", "ASSIGNED");
                    return item;
                }).toList();
    }

    @Transactional(readOnly = true)
    public CandidateMatchResultsResponse findMatches(String email, Long jobId) {
        return findMatches(email, jobId, null, null, null);
    }


    @Transactional(readOnly = true)
    public CandidateMatchResultsResponse findMatches(String email, Long jobId, Double minMatchPercentage, Integer minEvidenceArtifacts, String requiredEvidenceOutcome) {
        if (minMatchPercentage != null && (minMatchPercentage < 0 || minMatchPercentage > 100)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minMatchPercentage must be between 0 and 100");
        if (minEvidenceArtifacts != null && minEvidenceArtifacts < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "minEvidenceArtifacts cannot be negative");
        if (requiredEvidenceOutcome != null && !requiredEvidenceOutcome.isBlank()) {
            try { EvidenceReviewOutcome.valueOf(requiredEvidenceOutcome.trim().toUpperCase(Locale.ROOT)); }
            catch (IllegalArgumentException ex) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported evidence review outcome"); }
        }
        User recruiter = access.requireActor(email, "RECRUITER");
        access.requireApprovedRecruiter(recruiter.getId());

        JobDescription job = jobRepository.findByIdAndRecruiter_Id(jobId, recruiter.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Job description not found"));

        List<String> required = split(job.getRequiredSkillsText());
        List<String> preferred = split(job.getPreferredSkillsText());
        if (required.isEmpty()) return new CandidateMatchResultsResponse(List.of(), List.of());

        Instant now = Instant.now();
        Map<Long, ProfileShareGrant> eligibleGrants = new LinkedHashMap<>();
        for (ProfileShareGrant grant : shareRepository.findActiveGrantsForJob(job.getId(), now)) {
            if (grant.isActiveAt(now) && grant.isShareSkillClaims()
                    && grant.getStudent() != null && grant.getStudent().getId() != null) {
                eligibleGrants.putIfAbsent(grant.getStudent().getId(), grant);
            }
        }

        List<CandidateMatchResponse> matches = new ArrayList<>();
        for (Long studentId : eligibleGrants.keySet()) {
            CareerProfile profile = profileRepository.findByUserIdWithSelectedRole(studentId).orElse(null);
            if (profile == null) continue;

            List<SkillClaim> claims = claimRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(studentId);
            Set<Long> superseded = claims.stream()
                    .filter(c -> c.getSupersedesClaim() != null)
                    .map(c -> c.getSupersedesClaim().getId())
                    .collect(Collectors.toSet());

            Set<String> candidateSkills = claims.stream()
                    .filter(c -> !superseded.contains(c.getId()))
                    .map(c -> c.getSkill().getCanonicalName())
                    .filter(Objects::nonNull)
                    .map(RecruiterService::normalize)
                    .filter(s -> !s.isBlank())
                    .collect(Collectors.toCollection(LinkedHashSet::new));

            List<String> matched = required.stream()
                    .filter(req -> candidateSkills.contains(normalize(req)))
                    .toList();
            List<String> missing = required.stream()
                    .filter(req -> !candidateSkills.contains(normalize(req)))
                    .toList();

            // Preferred skills are reported separately and never change the
            // required-skill match percentage or exact/partial classification.
            List<String> matchedPreferred = preferred.stream()
                    .filter(skill -> candidateSkills.contains(normalize(skill)))
                    .toList();
            List<String> missingPreferred = preferred.stream()
                    .filter(skill -> !candidateSkills.contains(normalize(skill)))
                    .toList();

            double percentage = Math.round((matched.size() * 100.0 / required.size()) * 10.0) / 10.0;
            if (percentage <= 0) continue;

            String role = profile.getSelectedRole() != null
                    ? profile.getSelectedRole().getTitle()
                    : profile.getDesiredRole();

            ProfileShareGrant activeGrant = eligibleGrants.get(studentId);
            boolean evidenceShared = activeGrant.isShareEvidenceArtifacts();
            boolean reviewResultsShared = activeGrant.isShareReviewResults();
            int artifactCount = 0;
            Set<String> supportedSkills = new LinkedHashSet<>();
            Set<String> outcomes = new LinkedHashSet<>();
            if (evidenceShared) {
                for (SkillClaim claim : claims) {
                    if (superseded.contains(claim.getId())) continue;
                    List<EvidenceArtifact> artifacts = artifactRepository.findAllByClaim_IdOrderBySubmittedAtDescIdDesc(claim.getId());
                    for (EvidenceArtifact artifact : artifacts) {
                        if (artifactRepository.existsBySupersedesArtifact_Id(artifact.getId())) continue;
                        artifactCount++;
                        if (reviewResultsShared) {
                            EvidenceReview latest = evidenceReviewRepository.findFirstByArtifact_IdOrderByReviewedAtDescIdDesc(artifact.getId()).orElse(null);
                            if (latest != null) {
                                outcomes.add(latest.getOutcome().name());
                                if (latest.getOutcome() == EvidenceReviewOutcome.SUPPORTED || latest.getOutcome() == EvidenceReviewOutcome.PARTIALLY_SUPPORTED) supportedSkills.add(claim.getSkill().getCanonicalName());
                            }
                        }
                    }
                }
            }
            if (minMatchPercentage != null && percentage < minMatchPercentage) continue;
            if (minEvidenceArtifacts != null && artifactCount < minEvidenceArtifacts) continue;
            if (requiredEvidenceOutcome != null && !requiredEvidenceOutcome.isBlank()
                    && (!reviewResultsShared || !outcomes.contains(requiredEvidenceOutcome.trim().toUpperCase(Locale.ROOT)))) continue;
            matches.add(new CandidateMatchResponse(activeGrant.getId(), profile.getUser().getUserName(), role,
                    percentage, matched, missing, matchedPreferred, missingPreferred,
                    "ACTIVE_SHARE", artifactCount, List.copyOf(supportedSkills), List.copyOf(outcomes),
                    evidenceShared, reviewResultsShared, activeAssignments(studentId, recruiter.getId())));
        }

        matches.sort(Comparator.comparingDouble(CandidateMatchResponse::matchPercentage).reversed()
                .thenComparing(CandidateMatchResponse::candidateName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)));
        List<CandidateMatchResponse> exact = matches.stream()
                .filter(m -> m.matchPercentage() >= 100.0).toList();
        List<CandidateMatchResponse> partial = matches.stream()
                .filter(m -> m.matchPercentage() > 0.0 && m.matchPercentage() < 100.0).toList();
        return new CandidateMatchResultsResponse(exact, partial);
    }

    private static List<String> clean(List<String> values) {
        if (values == null) return List.of();
        return values.stream().filter(Objects::nonNull).map(String::trim)
                .filter(v -> !v.isBlank()).distinct().toList();
    }

    private static List<String> split(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.stream(text.split("\\s*[,;\\n]\\s*"))
                .map(String::trim).filter(s -> !s.isBlank()).distinct().toList();
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9+#.]+", " ").trim();
    }
}
