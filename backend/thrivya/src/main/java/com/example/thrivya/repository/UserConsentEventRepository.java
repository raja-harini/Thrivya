
package com.example.thrivya.repository;

import com.example.thrivya.model.UserConsentEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface UserConsentEventRepository
        extends JpaRepository<UserConsentEvent, Long> {

    Optional<UserConsentEvent>
    findFirstByUser_IdAndPolicy_IdOrderByEventAtDescIdDesc(
            Long userId,
            Long policyId
    );

    Optional<UserConsentEvent>
    findFirstByUser_IdAndPolicy_PurposeOrderByEventAtDescIdDesc(
            Long userId,
            String purpose
    );
}
