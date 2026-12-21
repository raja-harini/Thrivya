
package com.example.thrivya.repository;

import com.example.thrivya.model.ConsentPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ConsentPolicyRepository
        extends JpaRepository<ConsentPolicy, Long> {

    Optional<ConsentPolicy> findFirstByPurposeAndActiveTrue(
            String purpose
    );
}
