package com.example.thrivya.service;

import com.example.thrivya.model.CareerProfile;
import com.example.thrivya.model.ProfileSkill;
import com.example.thrivya.model.Skill;

import com.example.thrivya.repository.ProfileSkillRepository;
import com.example.thrivya.repository.SkillRepository;

import lombok.RequiredArgsConstructor;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ProfileSkillPersistenceService {

    private static final String RESUME_TEXT = "RESUME_TEXT";

    private static final String MANUAL_PROGRESS = "MANUAL_PROGRESS";

    private final ProfileSkillRepository profileSkillRepository;

    private final SkillRepository skillRepository;

    private final SkillExtractionService skillExtractionService;


    /**
     * Backward-compatible manual-skill merge.
     * Resume uploads must call refreshResumeSkills() explicitly.
     * Manual skills are stored under MANUAL_INPUT and never overwrite
     * the active resume-derived rows.
     */
    @Transactional
    public void mergeSkills(
            CareerProfile profile,
            List<SkillExtractionService.ExtractedSkill> incomingSkills
    ) {
        mergeManualSkills(profile, incomingSkills);
    }

    @Transactional
    public void mergeManualSkills(
            CareerProfile profile,
            List<SkillExtractionService.ExtractedSkill> incomingSkills
    ) {
        validateProfile(profile);

        if (incomingSkills == null || incomingSkills.isEmpty()) {
            throw new IllegalArgumentException(
                    "At least one manual skill is required"
            );
        }

        Map<String, IncomingResumeSkill> prepared =
                prepareIncomingResumeSkills(incomingSkills);

        if (prepared.isEmpty()) {
            throw new IllegalArgumentException(
                    "No valid manual skills were provided"
            );
        }

        for (Map.Entry<String, IncomingResumeSkill> item : prepared.entrySet()) {
            IncomingResumeSkill incoming = item.getValue();
            Skill skill = skillExtractionService.resolveCanonicalSkill(
                    incoming.name,
                    skillRepository
            );

            ProfileSkill row = profileSkillRepository
                    .findFirstByProfile_IdAndSkill_IdAndSource(
                            profile.getId(),
                            skill.getId(),
                            "MANUAL_INPUT"
                    )
                    .orElseGet(() -> ProfileSkill.builder()
                            .profile(profile)
                            .skill(skill)
                            .source("MANUAL_INPUT")
                            .active(true)
                            .build());

            row.setProfile(profile);
            row.setSkill(skill);
            row.setSource("MANUAL_INPUT");
            row.setActive(true);
            // A manual skill entry has no model extraction-confidence score.
            row.setConfidence(null);
            row.setEvidenceText(
                    combineEvidence(row.getEvidenceText(), incoming.evidenceText)
            );
            profileSkillRepository.save(row);
        }

        profileSkillRepository.flush();
    }


    /**
     * Refreshes resume-derived skills using the current resume extraction.
     *
     * Behavior:
     *
     * 1. Loads existing profile skills, including inactive rows.
     * 2. Identifies resume-derived rows only.
     * 3. Marks old resume-derived rows inactive.
     * 4. Reactivates or creates skills found in the current extraction.
     * 5. Replaces resume evidence instead of appending old evidence.
     * 6. Preserves manual input and manual progress rows.
     * 7. Does not delete profile skill rows.
     *
     * A null or empty extraction is rejected to protect existing data
     * if the resume parser fails or returns no usable skills.
     */
    @Transactional
    public void refreshResumeSkills(
            CareerProfile profile,
            List<SkillExtractionService.ExtractedSkill> incomingSkills
    ) {
        validateProfile(profile);

        if (incomingSkills == null) {
            throw new IllegalArgumentException(
                    "Resume skill extraction result cannot be null. "
                            + "Refresh aborted to protect existing data."
            );
        }

        Map<String, IncomingResumeSkill> incomingByKey =
                prepareIncomingResumeSkills(incomingSkills);

        if (incomingByKey.isEmpty()) {
            throw new IllegalArgumentException(
                    "No valid skills were extracted from the resume. "
                            + "Refresh aborted to protect existing data."
            );
        }

        /*
         * Load all rows, including inactive historical rows.
         *
         * Manual rows are loaded but will not be modified by
         * the resume refresh logic.
         */
        List<ProfileSkill> stored =
                profileSkillRepository
                        .findAllByProfileIdWithSkillIncludingInactive(
                                profile.getId()
                        );

        /*
         * Group resume-derived rows by canonical skill name.
         */
        Map<String, List<ProfileSkill>> existingResumeByKey =
                new LinkedHashMap<>();

        for (ProfileSkill entry : stored) {

            if (entry.getSkill() == null) {
                throw new IllegalStateException(
                        "A profile skill has no linked Skill"
                );
            }

            if (!isResumeSource(entry.getSource())) {
                continue;
            }

            String key =
                    skillExtractionService.canonicalKey(
                            entry.getSkill().getCanonicalName()
                    );

            if (key == null || key.isBlank()) {
                throw new IllegalStateException(
                        "A stored resume skill has an empty canonical name"
                );
            }

            existingResumeByKey
                    .computeIfAbsent(
                            key,
                            ignored -> new ArrayList<>()
                    )
                    .add(entry);
        }

        /*
         * Deactivate existing resume-derived rows only.
         *
         * Manual input, manual progress, project claims and other
         * non-resume sources are deliberately not modified.
         */
        for (List<ProfileSkill> rows
                : existingResumeByKey.values()) {

            for (ProfileSkill row : rows) {
                row.setActive(false);
            }
        }

        /*
         * Apply the current resume extraction.
         */
        for (Map.Entry<String, IncomingResumeSkill> item
                : incomingByKey.entrySet()) {

            String key = item.getKey();

            IncomingResumeSkill incoming = item.getValue();

            /*
             * Resolve the skill to the canonical Skill record.
             */
            Skill canonicalSkill =
                    skillExtractionService.resolveCanonicalSkill(
                            incoming.name,
                            skillRepository
                    );

            /*
             * Find previous resume rows for this skill.
             */
            List<ProfileSkill> matchingResumeRows =
                    existingResumeByKey.getOrDefault(
                            key,
                            List.of()
                    );

            /*
             * Reuse a RESUME_TEXT row where possible.
             *
             * If only a legacy resume source exists, create a new
             * RESUME_TEXT row and leave the legacy row inactive.
             */
            ProfileSkill entry =
                    chooseResumeTextRow(
                            matchingResumeRows,
                            canonicalSkill
                    );

            if (entry == null) {
                entry = ProfileSkill.builder()
                        .profile(profile)
                        .skill(canonicalSkill)
                        .source(RESUME_TEXT)
                        .active(true)
                        .build();
            }

            /*
             * Replace old resume evidence.
             *
             * Do NOT combine this with entry.getEvidenceText().
             * The old text may contain corrupted or outdated snippets.
             */
            entry.setProfile(profile);

            entry.setSkill(canonicalSkill);

            entry.setSource(RESUME_TEXT);

            entry.setConfidence(incoming.confidence);

            entry.setEvidenceText(
                    normalizeEvidence(incoming.evidenceText)
            );

            entry.setActive(true);

            profileSkillRepository.save(entry);
        }

        /*
         * Persist all changes in this transaction.
         *
         * Resume rows not found in the current extraction remain inactive.
         * No profile skill rows are deleted.
         */
        profileSkillRepository.flush();
    }


    /**
     * Stores manual learning progress.
     *
     * Resume refresh does not call this method.
     *
     * The latest reported level is stored in confidence.
     * Previous distinct learning notes are retained in evidenceText.
     *
     * This remains self-reported progress, not verified proficiency.
     */
    @Transactional
    public void updateProgress(
            CareerProfile profile,
            String rawSkillName,
            double reportedLevel,
            String updateText
    ) {
        validateProfile(profile);

        String name =
                skillExtractionService.normalizeSkill(
                        rawSkillName
                );

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Skill name is required"
            );
        }

        if (!Double.isFinite(reportedLevel)
                || reportedLevel < 0
                || reportedLevel > 100) {

            throw new IllegalArgumentException(
                    "Reported progress must be between 0 and 100"
            );
        }

        String key =
                skillExtractionService.canonicalKey(name);

        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException(
                    "Skill name could not be canonicalized"
            );
        }

        Skill canonicalSkill =
                skillExtractionService.resolveCanonicalSkill(
                        name,
                        skillRepository
                );

        /*
         * Include inactive rows so that an existing manual progress
         * row can be reactivated instead of creating a duplicate.
         */
        List<ProfileSkill> stored =
                profileSkillRepository
                        .findAllByProfileIdWithSkillIncludingInactive(
                                profile.getId()
                        );

        /*
         * Find the latest MANUAL_PROGRESS row for this skill.
         *
         * This does not select RESUME_TEXT or MANUAL_INPUT rows.
         */
        ProfileSkill progressEntry =
                stored.stream()
                        .filter(entry ->
                                entry.getSkill() != null
                                        && Objects.equals(
                                        skillExtractionService
                                                .canonicalKey(
                                                        entry.getSkill()
                                                                .getCanonicalName()
                                                ),
                                        key
                                )
                                        && MANUAL_PROGRESS.equals(
                                        entry.getSource()
                                )
                        )
                        .max(
                                Comparator.comparing(
                                        ProfileSkill::getId,
                                        Comparator.nullsFirst(
                                                Comparator.naturalOrder()
                                        )
                                )
                        )
                        .orElse(null);

        if (progressEntry == null) {
            progressEntry = ProfileSkill.builder()
                    .profile(profile)
                    .skill(canonicalSkill)
                    .source(MANUAL_PROGRESS)
                    .active(true)
                    .build();
        }

        progressEntry.setProfile(profile);

        progressEntry.setSkill(canonicalSkill);

        progressEntry.setSource(MANUAL_PROGRESS);

        progressEntry.setConfidence(reportedLevel);

        progressEntry.setActive(true);

        /*
         * Manual progress is learning history.
         *
         * Preserve previous notes and add the new distinct note.
         */
        progressEntry.setEvidenceText(
                combineEvidence(
                        progressEntry.getEvidenceText(),
                        updateText
                )
        );

        profileSkillRepository.saveAndFlush(progressEntry);
    }


    /**
     * Converts the current resume extraction into a map keyed by
     * canonical skill name.
     *
     * Duplicate mentions from the current resume are combined.
     * Old database evidence is never included here.
     */
    private Map<String, IncomingResumeSkill>
    prepareIncomingResumeSkills(
            List<SkillExtractionService.ExtractedSkill> incomingSkills
    ) {
        Map<String, IncomingResumeSkill> result =
                new LinkedHashMap<>();

        for (SkillExtractionService.ExtractedSkill incoming
                : incomingSkills) {

            if (incoming == null) {
                continue;
            }

            String name =
                    skillExtractionService.normalizeSkill(
                            incoming.name()
                    );

            if (name == null || name.isBlank()) {
                continue;
            }

            String key =
                    skillExtractionService.canonicalKey(name);

            if (key == null || key.isBlank()) {
                continue;
            }

            String evidence =
                    normalizeEvidence(
                            incoming.evidenceText()
                    );

            Double confidence =
                    incoming.confidence();

            /*
             * Accept only valid extraction confidence values.
             */
            if (confidence != null
                    && (!Double.isFinite(confidence)
                    || confidence < 0
                    || confidence > 100)) {

                confidence = null;
            }

            IncomingResumeSkill existing =
                    result.get(key);

            if (existing == null) {

                result.put(
                        key,
                        new IncomingResumeSkill(
                                name,
                                evidence,
                                confidence
                        )
                );

            } else {

                /*
                 * Combine duplicate evidence from the current
                 * extraction only.
                 */
                existing.evidenceText =
                        combineEvidence(
                                existing.evidenceText,
                                evidence
                        );

                if (confidence != null
                        && (existing.confidence == null
                        || confidence > existing.confidence)) {

                    existing.confidence = confidence;
                }
            }
        }

        return result;
    }


    /**
     * Selects an existing RESUME_TEXT row for reuse.
     *
     * Preference:
     * 1. Exact canonical Skill ID.
     * 2. Same canonical skill key.
     *
     * Manual rows are never selected.
     */
    private ProfileSkill chooseResumeTextRow(
            List<ProfileSkill> matchingRows,
            Skill canonicalSkill
    ) {
        if (matchingRows == null || matchingRows.isEmpty()) {
            return null;
        }

        Long canonicalSkillId =
                canonicalSkill.getId();

        /*
         * First preference: exact canonical Skill ID.
         */
        ProfileSkill exactMatch =
                matchingRows.stream()
                        .filter(entry ->
                                RESUME_TEXT.equals(
                                        entry.getSource()
                                )
                                        && entry.getSkill() != null
                                        && Objects.equals(
                                        entry.getSkill().getId(),
                                        canonicalSkillId
                                )
                        )
                        .min(
                                Comparator.comparing(
                                        ProfileSkill::getId,
                                        Comparator.nullsLast(
                                                Comparator.naturalOrder()
                                        )
                                )
                        )
                        .orElse(null);

        if (exactMatch != null) {
            return exactMatch;
        }

        /*
         * Second preference: RESUME_TEXT row with the same
         * canonical skill key.
         */
        return matchingRows.stream()
                .filter(entry ->
                        RESUME_TEXT.equals(
                                entry.getSource()
                        )
                )
                .min(
                        Comparator.comparing(
                                ProfileSkill::getId,
                                Comparator.nullsLast(
                                        Comparator.naturalOrder()
                                )
                        )
                )
                .orElse(null);
    }


    /**
     * Identifies resume-derived source records.
     *
     * Legacy resume source values are supported so they can be
     * deactivated during refresh.
     */
    private boolean isResumeSource(String source) {
        if (source == null) {
            return false;
        }

        String normalized =
                source.trim().toUpperCase(Locale.ROOT);

        return normalized.equals("RESUME_TEXT")
                || normalized.equals("RESUME")
                || normalized.equals("RESUME_DERIVED")
                || normalized.equals("RESUME_UPLOAD");
    }


    /**
     * Cleans a single evidence value.
     */
    private String normalizeEvidence(String evidence) {
        if (evidence == null || evidence.isBlank()) {
            return null;
        }

        return evidence.trim();
    }


    /**
     * Combines distinct evidence lines.
     *
     * Used for:
     * - duplicate skill mentions within the current resume extraction
     * - manual learning progress history
     *
     * Do not use this to append old resume evidence to new resume evidence.
     */
    private String combineEvidence(
            String existing,
            String incoming
    ) {
        String cleanExisting =
                normalizeEvidence(existing);

        String cleanIncoming =
                normalizeEvidence(incoming);

        if (cleanExisting == null
                && cleanIncoming == null) {
            return null;
        }

        if (cleanExisting == null) {
            return cleanIncoming;
        }

        if (cleanIncoming == null) {
            return cleanExisting;
        }

        Set<String> notes =
                new LinkedHashSet<>();

        addEvidenceLines(
                notes,
                cleanExisting
        );

        addEvidenceLines(
                notes,
                cleanIncoming
        );

        return String.join(
                "\n",
                notes
        );
    }


    /**
     * Adds non-empty, distinct evidence lines.
     */
    private void addEvidenceLines(
            Set<String> notes,
            String evidence
    ) {
        if (evidence == null || evidence.isBlank()) {
            return;
        }

        for (String line : evidence.split("\\R")) {

            String note = line.trim();

            if (!note.isBlank()) {
                notes.add(note);
            }
        }
    }


    /**
     * Validates the profile.
     */
    private void validateProfile(
            CareerProfile profile
    ) {
        if (profile == null || profile.getId() == null) {
            throw new IllegalArgumentException(
                    "Career profile is required"
            );
        }
    }


    /**
     * Internal representation of a skill extracted from
     * the currently active resume.
     */
    private static class IncomingResumeSkill {

        private final String name;

        private String evidenceText;

        private Double confidence;

        private IncomingResumeSkill(
                String name,
                String evidenceText,
                Double confidence
        ) {
            this.name = name;
            this.evidenceText = evidenceText;
            this.confidence = confidence;
        }
    }
}