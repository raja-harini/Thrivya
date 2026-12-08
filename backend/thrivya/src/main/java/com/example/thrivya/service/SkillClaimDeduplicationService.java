package com.example.thrivya.service;

import com.example.thrivya.model.SkillClaim;
import com.example.thrivya.model.User;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import com.example.thrivya.repository.EvidenceArtifactRepository;
import com.example.thrivya.repository.SkillClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;

/**
 * Keeps exactly one current claim for a student/canonical skill.
 * Historical revisions remain linked through supersedesClaim.
 */
@Service
@RequiredArgsConstructor
public class SkillClaimDeduplicationService {
    private final SkillClaimRepository claimRepository;
    private final EvidenceArtifactRepository artifactRepository;
    private final EntityManager entityManager;

    @Transactional
    public SkillClaim consolidateCurrent(Long studentId, Long skillId) {
        // Serialize claim creation/consolidation for this student so two
        // simultaneous source imports cannot both create a first claim.
        entityManager.find(User.class, studentId, LockModeType.PESSIMISTIC_WRITE);
        List<SkillClaim> all = claimRepository
                .findAllByUser_IdAndSkill_IdOrderByCreatedAtDescIdDesc(studentId, skillId);

        List<SkillClaim> current = all.stream()
                .filter(claim -> !claimRepository.existsBySupersedesClaim_Id(claim.getId()))
                .sorted(Comparator.comparing(SkillClaim::getId))
                .toList();

        if (current.isEmpty()) return null;

        SkillClaim canonical = current.get(0);
        for (int i = 1; i < current.size(); i++) {
            SkillClaim duplicate = current.get(i);
            canonical.mergeClaimText(duplicate.getClaimText());
            String duplicateProvenance = duplicate.getSourceProvenance();
            if (duplicateProvenance == null || duplicateProvenance.isBlank()) {
                duplicateProvenance = duplicate.getSourceType() + "#"
                        + (duplicate.getSourceRecordId() == null ? "legacy" : duplicate.getSourceRecordId())
                        + " | " + duplicate.getSkill().getCanonicalName()
                        + " | " + duplicate.getClaimText();
            }
            canonical.mergeSourceProvenance(duplicateProvenance);
            artifactRepository.reassignClaimId(duplicate.getId(), canonical.getId());
            claimRepository.delete(duplicate);
        }
        if (current.size() > 1) {
            claimRepository.saveAndFlush(canonical);
        }
        return canonical;
    }
}
