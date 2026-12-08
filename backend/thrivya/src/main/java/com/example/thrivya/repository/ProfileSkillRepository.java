package com.example.thrivya.repository;

import com.example.thrivya.model.ProfileSkill;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ProfileSkillRepository
        extends JpaRepository<ProfileSkill, Long> {

    /**
     * Returns active profile skills with their Skill entity loaded.
     */
    @EntityGraph(attributePaths = {"skill"})
    @Query("""
            SELECT ps
            FROM ProfileSkill ps
            WHERE ps.profile.id = :profileId
              AND ps.active = true
            ORDER BY ps.id
            """)
    List<ProfileSkill> findAllByProfileIdWithSkill(
            @Param("profileId") Long profileId
    );

    /**
     * Returns all rows, including inactive historical rows.
     *
     * Required for resume refresh and manual progress updates.
     */
    @EntityGraph(attributePaths = {"skill"})
    @Query("""
            SELECT ps
            FROM ProfileSkill ps
            WHERE ps.profile.id = :profileId
            ORDER BY ps.id
            """)
    List<ProfileSkill> findAllByProfileIdWithSkillIncludingInactive(
            @Param("profileId") Long profileId
    );

    /**
     * Returns active profile skills.
     */
    @EntityGraph(attributePaths = {"skill"})
    @Query("""
            SELECT ps
            FROM ProfileSkill ps
            WHERE ps.profile.id = :profileId
              AND ps.active = true
            ORDER BY ps.id
            """)
    List<ProfileSkill> findAllByProfileId(
            @Param("profileId") Long profileId
    );

    /**
     * Returns active skills for a particular source.
     */
    @EntityGraph(attributePaths = {"skill"})
    @Query("""
            SELECT ps
            FROM ProfileSkill ps
            WHERE ps.profile.id = :profileId
              AND ps.source = :source
              AND ps.active = true
            ORDER BY ps.id
            """)
    List<ProfileSkill> findAllByProfileIdAndSource(
            @Param("profileId") Long profileId,
            @Param("source") String source
    );

    /**
     * Returns all active skills for a profile.
     */
    @EntityGraph(attributePaths = {"skill"})
    @Query("""
            SELECT ps
            FROM ProfileSkill ps
            WHERE ps.profile.id = :profileId
              AND ps.active = true
            """)
    List<ProfileSkill> findAllByProfileIdAndActiveTrue(
            @Param("profileId") Long profileId
    );

    /**
     * Finds an active row for a particular skill and source.
     */
    Optional<ProfileSkill>
    findFirstByProfile_IdAndSkill_IdAndSourceAndActiveTrue(
            Long profileId,
            Long skillId,
            String source
    );

    /**
     * Finds a row regardless of its active status.
     */
    Optional<ProfileSkill>
    findFirstByProfile_IdAndSkill_IdAndSource(
            Long profileId,
            Long skillId,
            String source
    );

    /**
     * Do not add deleteAllByProfileId() here.
     *
     * Resume refresh must never delete all profile skills because
     * manual claims and manual progress must be preserved.
     */
}