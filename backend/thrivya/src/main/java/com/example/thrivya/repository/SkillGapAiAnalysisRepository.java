package com.example.thrivya.repository;

import com.example.thrivya.model.SkillGapAiAnalysis;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface SkillGapAiAnalysisRepository
        extends JpaRepository<SkillGapAiAnalysis, Long> {

    @EntityGraph(attributePaths = {"profile", "role"})
    Optional<SkillGapAiAnalysis>
    findTopByProfileIdAndRoleIdOrderByCreatedAtDescIdDesc(
            Long profileId,
            Long roleId
    );
}
