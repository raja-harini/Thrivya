package com.example.thrivya.service;

import com.example.thrivya.model.SkillClaim;
import com.example.thrivya.model.User;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Verifies every provenance reference against the owning student's ID before
 * exposing source excerpts in a career profile. Filenames and display labels
 * are deliberately not used as ownership identifiers.
 *
 * Legacy or malformed provenance is hidden rather than trusted. This class
 * does not delete or modify database records.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ClaimProvenanceOwnershipService {

    private final EntityManager entityManager;

    public List<String> getOwnedProvenanceLines(User owner, SkillClaim claim) {
        if (owner == null || owner.getId() == null
                || claim == null || claim.getUser() == null
                || claim.getUser().getId() == null
                || !owner.getId().equals(claim.getUser().getId())) {
            return List.of();
        }

        String raw = claim.getSourceProvenance();
        if (raw == null || raw.isBlank()) {
            return List.of();
        }

        List<String> verified = new ArrayList<>();
        for (String rawLine : normalizeLineBreaks(raw).split("\\R")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            String[] parts = line.split("\\s+\\|\\s+", 3);
            if (parts.length < 2) {
                continue;
            }

            int marker = parts[0].indexOf('#');
            if (marker <= 0 || marker == parts[0].length() - 1) {
                continue;
            }

            String sourceType = parts[0].substring(0, marker)
                    .trim().toUpperCase(Locale.ROOT);
            String sourceId = parts[0].substring(marker + 1).trim();

            if (isOwnedSource(owner.getId(), sourceType, sourceId)) {
                verified.add(line);
            }
        }

        return List.copyOf(verified);
    }

    public boolean isOwnedPrimarySource(User owner, SkillClaim claim) {
        if (owner == null || claim == null || claim.getUser() == null
                || owner.getId() == null || claim.getUser().getId() == null
                || !owner.getId().equals(claim.getUser().getId())) {
            return false;
        }

        String type = claim.getSourceType();
        if (type == null || type.isBlank()) {
            return false;
        }

        if ("MANUAL_INPUT".equalsIgnoreCase(type)) {
            return claim.getSourceRecordId() == null;
        }

        return claim.getSourceRecordId() != null
                && isOwnedSource(owner.getId(), type, claim.getSourceRecordId().toString());
    }

    public List<String> getSourceTypes(
            List<String> verifiedLines,
            String primarySourceType,
            boolean primarySourceOwned
    ) {
        Set<String> types = new LinkedHashSet<>();
        if (verifiedLines != null) {
            for (String line : verifiedLines) {
                int marker = line.indexOf('#');
                if (marker > 0) {
                    types.add(line.substring(0, marker).trim());
                }
            }
        }
        if (primarySourceOwned && primarySourceType != null
                && !primarySourceType.isBlank()) {
            types.add(primarySourceType);
        }
        return List.copyOf(types);
    }

    private boolean isOwnedSource(Long ownerId, String sourceType, String rawId) {
        if ("MANUAL_INPUT".equals(sourceType)) {
            return "profile".equalsIgnoreCase(rawId)
                    || "manual".equalsIgnoreCase(rawId);
        }

        final String entityName = switch (sourceType) {
            case "RESUME_TEXT", "RESUME", "RESUME_DERIVED", "RESUME_UPLOAD" -> "Resume";
            case "MANUAL_PROGRESS" -> "SkillProgressUpdate";
            case "STUDENT_PROJECT" -> "StudentProject";
            case "PROJECT_EVIDENCE" -> "ProjectEvidence";
            default -> null;
        };

        if (entityName == null) {
            return false;
        }

        final Long sourceId;
        try {
            sourceId = Long.valueOf(rawId);
        } catch (NumberFormatException exception) {
            return false;
        }

        Long count = entityManager.createQuery(
                        "select count(source) from " + entityName
                                + " source where source.id = :sourceId "
                                + "and source.user.id = :ownerId",
                        Long.class
                )
                .setParameter("sourceId", sourceId)
                .setParameter("ownerId", ownerId)
                .getSingleResult();

        return count != null && count > 0;
    }

    private String normalizeLineBreaks(String value) {
        return value
                .replace("\\r\\n", "\n")
                .replace("\\n", "\n")
                .replace("\\r", "\n")
                .replace("\r\n", "\n")
                .replace('\r', '\n');
    }
}
