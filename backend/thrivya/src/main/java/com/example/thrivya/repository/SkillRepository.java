package com.example.thrivya.repository;

import com.example.thrivya.model.Skill;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SkillRepository extends JpaRepository<Skill, Long> {

    List<Skill> findAllByCanonicalNameIgnoreCaseOrderByIdAsc(
            String canonicalName
    );

    default Optional<Skill> findByCanonicalNameIgnoreCase(
            String canonicalName
    ) {
        return findAllByCanonicalNameIgnoreCaseOrderByIdAsc(canonicalName)
                .stream()
                .findFirst();
    }
}