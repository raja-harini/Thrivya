package com.example.thrivya.service;

import com.example.thrivya.dto.request.CreateProfileShareRequest;
import com.example.thrivya.dto.response.ProfileShareResponse;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.ProfileShareGrantRepository;
import com.example.thrivya.repository.JobDescriptionRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static com.example.thrivya.service.EvidenceAccessService.error;

@Service
@RequiredArgsConstructor
public class ProfileShareService {

    private final ProfileShareGrantRepository shareRepository;
    private final JobDescriptionRepository jobRepository;
    private final EvidenceAccessService access;
    private final EntityManager entityManager;

    @Value("${thrivya.evidence.max-share-days:30}")
    private long maxShareDays;

    @Transactional
    public ProfileShareResponse create(
            String email,
            CreateProfileShareRequest request
    ) {
        User student = access.requireActor(
                email,
                "STUDENT"
        );

        /*
         * Serialize share replacement for this student.
         */
        entityManager.lock(
                student,
                LockModeType.PESSIMISTIC_WRITE
        );

        JobDescription job = jobRepository.findById(request.getJobDescriptionId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Job opportunity not found"));
        if (!"OPEN".equalsIgnoreCase(job.getStatus())) {
            throw error(HttpStatus.GONE, "This job opportunity is no longer accepting profile shares");
        }
        User recruiter = access.requireApprovedRecruiter(job.getRecruiter().getId());
        if (student.getId().equals(recruiter.getId())) {
            throw error(HttpStatus.BAD_REQUEST, "A student cannot share with themselves");
        }

        Instant now = Instant.now();

        if (maxShareDays <= 0) {
            throw error(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "Invalid sharing-duration configuration"
            );
        }

        Instant latestAllowed =
                now.plus(
                        Duration.ofDays(maxShareDays)
                );

        if (request.getExpiresAt() == null
                || !request.getExpiresAt().isAfter(now)
                || request.getExpiresAt()
                .isAfter(latestAllowed)) {
            throw error(
                    HttpStatus.BAD_REQUEST,
                    "Expiry must be in the future and within "
                            + maxShareDays
                            + " days"
            );
        }

        /*
         * Replace existing active grants for this pair.
         * Permissions are never unioned across old grants.
         */
        List<ProfileShareGrant> existing =
                shareRepository.findActiveGrantsForStudentRecruiterAndJob(
                        student.getId(), recruiter.getId(), job.getId(), now);

        for (ProfileShareGrant grant : existing) {
            grant.revoke();

            access.audit(
                    student,
                    "PROFILE_SHARE_GRANT",
                    grant.getId(),
                    "SHARE_REVOKED",
                    "Previous grant replaced by a new sharing decision."
            );
        }

        shareRepository.saveAll(existing);
        shareRepository.flush();

        ProfileShareGrant saved =
                shareRepository.saveAndFlush(
                        ProfileShareGrant.builder()
                                .student(student)
                                .recruiter(recruiter)
                                .jobDescription(job)
                                .shareSkillClaims(
                                        request.isShareSkillClaims()
                                )
                                .shareEvidenceArtifacts(
                                        request.isShareEvidenceArtifacts()
                                )
                                .shareReviewResults(
                                        request.isShareReviewResults()
                                )
                                .expiresAt(
                                        request.getExpiresAt()
                                )
                                .build()
                );

        access.audit(
                student,
                "PROFILE_SHARE_GRANT",
                saved.getId(),
                "PROFILE_SHARED",
                "Student granted time-limited access to this specific company job opportunity and its permitted career profile scope."
        );

        return access.toShareResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<com.example.thrivya.dto.response.RecruiterJobResponse> getShareableJobs(String email) {
        access.requireActor(email, "STUDENT");
        return jobRepository.findAllByStatusOrderByCreatedAtDesc("OPEN").stream()
                .filter(job -> {
                    try { access.requireApprovedRecruiter(job.getRecruiter().getId()); return true; }
                    catch (org.springframework.web.server.ResponseStatusException ex) { return false; }
                })
                .filter(job -> job.getCompanyName() != null && !job.getCompanyName().isBlank())
                .map(com.example.thrivya.dto.response.RecruiterJobResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ProfileShareResponse> getMyShares(
            String email
    ) {
        User student = access.requireActor(
                email,
                "STUDENT"
        );

        return shareRepository
                .findAllByStudent_IdOrderByCreatedAtDescIdDesc(
                        student.getId()
                )
                .stream()
                .map(access::toShareResponse)
                .toList();
    }

    @Transactional
    public ProfileShareResponse revoke(
            String email,
            Long shareId
    ) {
        User student = access.requireActor(
                email,
                "STUDENT"
        );

        entityManager.lock(
                student,
                LockModeType.PESSIMISTIC_WRITE
        );

        ProfileShareGrant grant =
                shareRepository
                        .findByIdAndStudent_Id(
                                shareId,
                                student.getId()
                        )
                        .orElseThrow(() ->
                                error(
                                        HttpStatus.NOT_FOUND,
                                        "Sharing grant not found"
                                ));

        if (grant.getRevokedAt() == null) {
            grant.revoke();
            shareRepository.saveAndFlush(grant);

            access.audit(
                    student,
                    "PROFILE_SHARE_GRANT",
                    grant.getId(),
                    "SHARE_REVOKED",
                    "Student revoked recruiter access."
            );
        }

        return access.toShareResponse(grant);
    }

    @Transactional(readOnly = true)
    public ProfileShareGrant requireActiveGrantById(User recruiter, Long shareId, Long jobId) {
        access.requireApprovedRecruiter(recruiter.getId());
        ProfileShareGrant grant = shareRepository.findByIdAndRecruiter_Id(shareId, recruiter.getId())
                .orElseThrow(() -> error(HttpStatus.NOT_FOUND, "Shared profile not found"));
        if (jobId == null || grant.getJobDescription() == null
                || !jobId.equals(grant.getJobDescription().getId())
                || !grant.isActiveAt(Instant.now())) {
            throw error(HttpStatus.NOT_FOUND, "Shared profile not found");
        }
        return grant;
    }

    @Transactional(readOnly = true)
    public ProfileShareGrant requireActiveGrant(
            User recruiter,
            Long studentId,
            Long jobId
    ) {
        access.requireApprovedRecruiter(
                recruiter.getId()
        );

        /*
         * Query the grant before loading the student record.
         * A recruiter without a grant receives the same 404 for an
         * existing or non-existing student ID, reducing account enumeration.
         */
        if (jobId == null) {
            throw error(HttpStatus.NOT_FOUND, "Shared profile not found");
        }
        List<ProfileShareGrant> active = shareRepository.findActiveGrantsForStudentRecruiterAndJob(
                studentId, recruiter.getId(), jobId, Instant.now());

        if (active.isEmpty()) {
            throw error(
                    HttpStatus.NOT_FOUND,
                    "Shared profile not found"
            );
        }

        /*
         * Defensive policy for any pre-existing duplicates:
         * use the newest applicable grant, never combine them.
         */
        return active.get(0);
    }
}