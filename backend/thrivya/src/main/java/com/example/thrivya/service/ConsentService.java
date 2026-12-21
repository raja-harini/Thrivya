
package com.example.thrivya.service;

import com.example.thrivya.dto.response.ConsentPolicyResponse;
import com.example.thrivya.dto.response.ConsentStatusResponse;
import com.example.thrivya.model.ConsentPolicy;
import com.example.thrivya.model.User;
import com.example.thrivya.model.UserConsentEvent;
import com.example.thrivya.repository.ConsentPolicyRepository;
import com.example.thrivya.repository.UserConsentEventRepository;
import com.example.thrivya.repository.UserRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class ConsentService {

    private static final String PURPOSE =
            "RESUME_CATEGORY_CLASSIFICATION";

    private static final String GRANTED = "GRANTED";
    private static final String WITHDRAWN = "WITHDRAWN";
    private static final String SOURCE = "PRIVACY_SETTINGS";

    private final UserRepository userRepository;
    private final ConsentPolicyRepository consentPolicyRepository;
    private final UserConsentEventRepository consentEventRepository;

    @Transactional(readOnly = true)
    public ConsentPolicyResponse getActivePolicy() {

        ConsentPolicy policy = getCurrentPolicy();

        return ConsentPolicyResponse.builder()
                .policyId(policy.getId())
                .purpose(policy.getPurpose())
                .policyVersion(policy.getPolicyVersion())
                .noticeText(policy.getNoticeText())
                .effectiveAt(policy.getEffectiveAt())
                .build();
    }

    @Transactional(readOnly = true)
    public ConsentStatusResponse getConsentStatus(String email) {

        User user = getAuthenticatedUser(email);
        ConsentPolicy policy = getCurrentPolicy();

        Optional<UserConsentEvent> latestEvent =
                findLatestEventForActivePolicy(user, policy);

        return buildStatusResponse(policy, latestEvent);
    }

    /**
     * Checks whether the authenticated user has granted
     * consent to the currently active policy.
     *
     * Only the latest event for the active policy is considered.
     */
    @Transactional(readOnly = true)
    public boolean hasActiveConsent(String email) {

        User user = getAuthenticatedUser(email);

        Optional<ConsentPolicy> activePolicy =
                consentPolicyRepository
                        .findFirstByPurposeAndActiveTrue(PURPOSE);

        // Fail closed when no active policy exists.
        if (activePolicy.isEmpty()) {
            return false;
        }

        Optional<UserConsentEvent> latestEvent =
                findLatestEventForActivePolicy(
                        user,
                        activePolicy.get()
                );

        return latestEvent.isPresent()
                && GRANTED.equals(
                latestEvent.get().getConsentStatus()
        );
    }

    @Transactional
    public ConsentStatusResponse grantConsent(String email) {

        User user = getAuthenticatedUser(email);
        ConsentPolicy policy = getCurrentPolicy();

        Optional<UserConsentEvent> latestEvent =
                findLatestEventForActivePolicy(user, policy);

        // Avoid duplicate grants.
        if (latestEvent.isPresent()
                && GRANTED.equals(
                latestEvent.get().getConsentStatus()
        )) {

            return buildStatusResponse(policy, latestEvent);
        }

        UserConsentEvent event = UserConsentEvent.builder()
                .user(user)
                .policy(policy)
                .consentStatus(GRANTED)
                .eventAt(Instant.now())
                .source(SOURCE)
                .relatedEvent(null)
                .build();

        UserConsentEvent savedEvent =
                consentEventRepository.save(event);

        return buildStatusResponse(
                policy,
                Optional.of(savedEvent)
        );
    }

    @Transactional
    public ConsentStatusResponse withdrawConsent(String email) {

        User user = getAuthenticatedUser(email);

        // Find the latest event across all policy versions.
        Optional<UserConsentEvent> latestEvent =
                consentEventRepository
                        .findFirstByUser_IdAndPolicy_PurposeOrderByEventAtDescIdDesc(
                                user.getId(),
                                PURPOSE
                        );

        if (latestEvent.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "No consent history exists to withdraw."
            );
        }

        UserConsentEvent previousEvent = latestEvent.get();

        ConsentPolicy activePolicy = getCurrentPolicy();

        // Repeated withdrawal is idempotent.
        if (WITHDRAWN.equals(previousEvent.getConsentStatus())) {

            return buildStatusResponse(
                    activePolicy,
                    findLatestEventForActivePolicy(
                            user,
                            activePolicy
                    )
            );
        }

        if (!GRANTED.equals(previousEvent.getConsentStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Consent cannot be withdrawn from its current state."
            );
        }

        UserConsentEvent withdrawalEvent =
                UserConsentEvent.builder()
                        .user(user)
                        .policy(previousEvent.getPolicy())
                        .consentStatus(WITHDRAWN)
                        .eventAt(Instant.now())
                        .source(SOURCE)
                        .relatedEvent(previousEvent)
                        .build();

        consentEventRepository.save(withdrawalEvent);

        // Report the status for the currently active policy.
        return buildStatusResponse(
                activePolicy,
                findLatestEventForActivePolicy(
                        user,
                        activePolicy
                )
        );
    }

    private Optional<UserConsentEvent> findLatestEventForActivePolicy(
            User user,
            ConsentPolicy policy
    ) {

        return consentEventRepository
                .findFirstByUser_IdAndPolicy_IdOrderByEventAtDescIdDesc(
                        user.getId(),
                        policy.getId()
                );
    }

    private User getAuthenticatedUser(String email) {

        return userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.UNAUTHORIZED,
                                "Authenticated user record not found."
                        )
                );
    }

    private ConsentPolicy getCurrentPolicy() {

        return consentPolicyRepository
                .findFirstByPurposeAndActiveTrue(PURPOSE)
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.NOT_FOUND,
                                "No active resume classification consent policy exists."
                        )
                );
    }

    private ConsentStatusResponse buildStatusResponse(
            ConsentPolicy policy,
            Optional<UserConsentEvent> event
    ) {

        UserConsentEvent latest = event.orElse(null);

        boolean granted = latest != null
                && GRANTED.equals(latest.getConsentStatus());

        return ConsentStatusResponse.builder()
                .policyId(policy.getId())
                .purpose(policy.getPurpose())
                .policyVersion(policy.getPolicyVersion())
                .consentGranted(granted)
                .consentStatus(
                        latest == null
                                ? null
                                : latest.getConsentStatus()
                )
                .latestEventId(
                        latest == null ? null : latest.getId()
                )
                .latestEventAt(
                        latest == null ? null : latest.getEventAt()
                )
                .latestEventSource(
                        latest == null ? null : latest.getSource()
                )
                .build();
    }
}
