package com.example.thrivya.service;

import com.example.thrivya.dto.response.ClaimImportResponse;
import com.example.thrivya.model.SkillClaim;
import com.example.thrivya.model.User;
import com.example.thrivya.repository.SkillClaimRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ClaimImportService {

    private final SkillClaimRepository claimRepository;
    private final EvidenceAccessService access;
    private final CareerClaimSyncService claimSyncService;

    /**
     * Uses the same idempotent sync path as the explicit sync endpoint.
     * This avoids a second import implementation with different duplicate
     * behavior and includes resume, manual, progress and project sources.
     */
    @Transactional
    public ClaimImportResponse importFromProfile(String email) {
        User student = access.requireActor(email, "STUDENT");

        List<SkillClaim> before = claimRepository
                .findAllByUser_IdOrderByCreatedAtDescIdDesc(student.getId());
        Set<Long> beforeIds = before.stream()
                .map(SkillClaim::getId)
                .collect(Collectors.toSet());
        Set<Long> alreadyClaimedSkillIds = before.stream()
                .filter(claim -> !claimRepository.existsBySupersedesClaim_Id(claim.getId()))
                .map(claim -> claim.getSkill().getId())
                .collect(Collectors.toSet());

        int created = claimSyncService.syncFromProfile(email);

        List<SkillClaim> after = claimRepository
                .findAllByUser_IdOrderByCreatedAtDescIdDesc(student.getId());
        List<String> createdSkills = new ArrayList<>();
        Set<Long> seenSkillIds = new HashSet<>();
        for (SkillClaim claim : after) {
            if (beforeIds.contains(claim.getId())
                    || claimRepository.existsBySupersedesClaim_Id(claim.getId())
                    || !seenSkillIds.add(claim.getSkill().getId())) {
                continue;
            }
            createdSkills.add(claim.getSkill().getCanonicalName());
        }

        int alreadyClaimed = alreadyClaimedSkillIds.size();
        return ClaimImportResponse.builder()
                .created(created)
                .alreadyClaimed(alreadyClaimed)
                .notImported(0)
                .createdSkills(createdSkills)
                .notImportedReasons(List.of())
                .message(created == 0
                        ? "No new skill claims were needed. Existing claims were refreshed with source context."
                        : created + " unique skill claim(s) created. Source context was combined where a claim already existed; claims remain self-reported until reviewed.")
                .build();
    }
}
