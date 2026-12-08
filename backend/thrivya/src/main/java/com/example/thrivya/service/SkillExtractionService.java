
package com.example.thrivya.service;

import com.example.thrivya.model.Skill;
import com.example.thrivya.repository.SkillRepository;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
public class SkillExtractionService {

    private static final Map<String, String> CANONICAL_SKILLS =
            createSkillMap();

    /*
     * URL, email and phone patterns.
     * These are removed before skill detection and evidence selection.
     */
    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)\\b(?:https?://|www\\.)\\S+|\\b[a-z0-9.-]+\\.(?:com|org|net|edu|in|io|dev|co)\\b\\S*"
    );

    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "(?i)\\b[A-Z0-9._%+-]+@[A-Z0-9.-]+\\.[A-Z]{2,}\\b"
    );

    private static final Pattern PHONE_PATTERN = Pattern.compile(
            "(?<!\\w)(?:\\+?\\d[\\d\\s().-]{7,}\\d)(?!\\w)"
    );

    /*
     * Lines containing these patterns are likely code fragments,
     * stack traces or programming syntax rather than resume evidence.
     */
    private static final List<Pattern> CODE_PATTERNS = List.of(
            Pattern.compile("(?i)\\bpublic\\s+(?:static\\s+)?(?:class|interface|enum)\\b"),
            Pattern.compile("(?i)\\bprivate\\s+(?:static\\s+)?\\w+\\s+\\w+\\s*\\("),
            Pattern.compile("(?i)\\bimport\\s+(?:java|org|com)\\.[\\w.*]+"),
            Pattern.compile("(?i)\\bpackage\\s+[a-z][\\w.]*\\s*;"),
            Pattern.compile("\\bSystem\\.out\\."),
            Pattern.compile("\\bconsole\\.log\\s*\\("),
            Pattern.compile("\\breturn\\s+[\\w.(]"),
            Pattern.compile("=>"),
            Pattern.compile("[{}]{1,}"),
            Pattern.compile("(?<!\\w);\\s*$"),
            Pattern.compile("(?i)\\b(?:stacktrace|exception in thread|at\\s+[\\w.$]+\\()")
    );

    /*
     * Resume sections where skill mentions are relevant.
     */
    private static final Set<String> RELEVANT_SECTIONS = Set.of(
            "summary",
            "professional summary",
            "career summary",
            "objective",
            "career objective",
            "skills",
            "technical skills",
            "core skills",
            "skill set",
            "technical expertise",
            "core competencies",
            "experience",
            "work experience",
            "professional experience",
            "internship",
            "internships",
            "projects",
            "academic projects",
            "personal projects",
            "education",
            "certifications",
            "certificates",
            "training",
            "coursework",
            "research",
            "achievements"
    );

    /*
     * Sections that should not be used as skill evidence.
     */
    private static final Set<String> IRRELEVANT_SECTIONS = Set.of(
            "contact",
            "contact details",
            "personal details",
            "personal information",
            "hobbies",
            "interests",
            "references",
            "declaration"
    );

    /*
     * Canonical skill aliases, ordered longest-first.
     * This helps avoid matching a shorter alias when a longer
     * skill name appears in the same text.
     */
    private static final List<SkillAlias> SKILL_ALIASES =
            createSkillAliases();

    public List<ExtractedSkill> extractFromManualText(
            String skillsText
    ) {
        if (skillsText == null || skillsText.isBlank()) {
            return List.of();
        }

        Map<String, ExtractedSkill> unique =
                new LinkedHashMap<>();

        for (String part : skillsText.split("[,;\\r\\n|]+")) {
            String name = normalizeSkill(part);

            if (name == null) {
                continue;
            }

            unique.putIfAbsent(
                    canonicalKey(name),
                    new ExtractedSkill(
                            name,
                            "MANUAL_INPUT",
                            1.0,
                            "Entered by the user"
                    )
            );
        }

        return new ArrayList<>(unique.values());
    }

    public List<ExtractedSkill> extractFromResumeText(
            String resumeText
    ) {
        if (resumeText == null || resumeText.isBlank()) {
            return List.of();
        }

        String cleanedText = cleanResumeText(resumeText);

        String[] lines = cleanedText.split("\\R");

        /*
         * Store one skill per canonical key.
         * If the skill appears in multiple places, retain
         * the strongest evidence line.
         */
        Map<String, EvidenceCandidate> unique =
                new LinkedHashMap<>();

        boolean relevantSection = true;
        int sectionPriority = 1;

        for (String rawLine : lines) {

            String line = cleanEvidenceLine(rawLine);

            if (line.isBlank()) {
                continue;
            }

            /*
             * Detect section headings and update section state.
             */
            SectionResult sectionResult =
                    detectSection(line);

            if (sectionResult.headingFound()) {

                relevantSection =
                        sectionResult.relevant();

                sectionPriority =
                        sectionResult.priority();

                line = sectionResult.remainingText();

                if (line.isBlank()) {
                    continue;
                }
            }

            /*
             * Skip content from irrelevant sections.
             */
            if (!relevantSection) {
                continue;
            }

            /*
             * Reject URLs, contact information and likely code.
             */
            if (isUnusableEvidenceLine(line)) {
                continue;
            }

            /*
             * Split the line into sentence or bullet fragments.
             * The skill evidence will be taken from the
             * fragment containing the actual skill mention.
             */
            List<String> fragments =
                    splitIntoEvidenceFragments(line);

            for (String fragment : fragments) {

                String evidence =
                        cleanEvidenceLine(fragment);

                if (evidence.isBlank()) {
                    continue;
                }

                if (isUnusableEvidenceLine(evidence)) {
                    continue;
                }

                List<SkillMatch> matches =
                        findSkillMatches(evidence);

                for (SkillMatch match : matches) {

                    String canonicalName =
                            match.canonicalName();

                    String key =
                            canonicalKey(canonicalName);

                    /*
                     * Keep the exact sentence or bullet.
                     * Do not create a nearby arbitrary excerpt.
                     */
                    String evidenceText =
                            evidence.trim();

                    EvidenceCandidate candidate =
                            new EvidenceCandidate(
                                    new ExtractedSkill(
                                            canonicalName,
                                            "RESUME_TEXT",
                                            0.90,
                                            evidenceText
                                    ),
                                    sectionPriority,
                                    evidenceText.length()
                            );

                    EvidenceCandidate existing =
                            unique.get(key);

                    if (existing == null
                            || candidate.isBetterThan(existing)) {

                        unique.put(key, candidate);
                    }
                }
            }
        }

        /*
         * PDF text extraction can flatten a multi-column resume into
         * one long line. The line-based evidence pass above intentionally
         * rejects badly merged lines, so run a conservative whole-text
         * fallback to recover skill mentions without requiring line breaks.
         *
         * Fallback evidence remains RESUME_TEXT/self-reported. It is not
         * a reviewer decision and must never count as verified competence.
         */
        for (ExtractedSkill fallbackSkill :
                extractFallbackSkills(cleanedText)) {

            unique.putIfAbsent(
                    canonicalKey(fallbackSkill.name()),
                    new EvidenceCandidate(
                            fallbackSkill,
                            1,
                            fallbackSkill.evidenceText() == null
                                    ? 0
                                    : fallbackSkill.evidenceText().length()
                    )
            );
        }

        return unique.values()
                .stream()
                .map(EvidenceCandidate::skill)
                .collect(Collectors.toCollection(ArrayList::new));
    }

    /**
     * Fallback for PDFs whose layout extraction merges columns or
     * removes expected line breaks. Strip contact URLs first, then
     * match only the controlled canonical skill dictionary.
     */
    private List<ExtractedSkill> extractFallbackSkills(String rawText) {
        if (rawText == null || rawText.isBlank()) {
            return List.of();
        }

        String searchable = rawText
                .replace('\u00A0', ' ')
                .replace('\u200B', ' ')
                .replace('\uFEFF', ' ')
                .replaceAll("(?i)\\bhttps?://\\S+", " ")
                .replaceAll("(?i)\\bwww\\.\\S+", " ")
                .replaceAll(
                        "(?i)\\b[a-z0-9.-]+\\.(?:com|org|net|edu|in|io|dev|co)\\b\\S*",
                        " "
                );

        searchable = EMAIL_PATTERN.matcher(searchable).replaceAll(" ");
        searchable = PHONE_PATTERN.matcher(searchable).replaceAll(" ");

        Map<String, ExtractedSkill> found = new LinkedHashMap<>();

        for (SkillAlias alias : SKILL_ALIASES) {
            Matcher matcher = alias.pattern().matcher(searchable);

            while (matcher.find()) {
                String canonical = alias.canonicalName();
                String key = canonicalKey(canonical);

                if (found.containsKey(key)) {
                    continue;
                }

                int start = Math.max(0, matcher.start() - 90);
                int end = Math.min(searchable.length(), matcher.end() + 90);

                String context = searchable.substring(start, end)
                        .replaceAll("\\s+", " ")
                        .trim();

                if (context.length() > 220) {
                    context = context.substring(0, 220).trim();
                }

                found.put(
                        key,
                        new ExtractedSkill(
                                canonical,
                                "RESUME_TEXT",
                                0.75,
                                context
                        )
                );
            }
        }

        return new ArrayList<>(found.values());
    }

    /*
     * Normalize common PDF text extraction artifacts.
     * Preserve line breaks because they are important
     * for separating resume sections and bullets.
     */
    private String cleanResumeText(String text) {

        return text
                .replace('\u00A0', ' ')
                .replace('\u200B', ' ')
                .replace('\uFEFF', ' ')
                .replace('\u2022', '\n')
                .replace('\u25AA', '\n')
                .replace('\u25AB', '\n')
                .replace('\u25CF', '\n')
                .replace('\u2023', '\n')
                .replace('\u2013', '-')
                .replace('\u2014', '-')
                .replaceAll("[\\t\\x0B\\f]+", " ")
                .replaceAll("[ ]{2,}", " ")
                .replaceAll("\\n[ ]+", "\n")
                .trim();
    }

    /*
     * Remove contact data and URLs from the evidence line.
     * This also prevents a URL containing a skill name
     * from being treated as skill evidence.
     */
    private String cleanEvidenceLine(String rawLine) {

        if (rawLine == null) {
            return "";
        }

        String cleaned = rawLine
                .replace('\u00A0', ' ')
                .replaceAll("(?i)\\bhttps?://\\S+", " ")
                .replaceAll("(?i)\\bwww\\.\\S+", " ")
                .replaceAll(
                        "(?i)\\b[a-z0-9.-]+\\.(?:com|org|net|edu|in|io|dev|co)\\b\\S*",
                        " "
                );

        cleaned = URL_PATTERN.matcher(cleaned)
                .replaceAll(" ");

        cleaned = EMAIL_PATTERN.matcher(cleaned)
                .replaceAll(" ");

        cleaned = PHONE_PATTERN.matcher(cleaned)
                .replaceAll(" ");

        return cleaned
                .replaceAll("\\s+", " ")
                .replaceAll("^[\\s•▪◦*\\-]+", "")
                .replaceAll("[\\s•▪◦*\\-]+$", "")
                .trim();
    }

    /*
     * Detect section headings.
     *
     * Example:
     * TECHNICAL SKILLS
     * Java, Python, SQL
     *
     * The first line changes the section state.
     */
    private SectionResult detectSection(String line) {

        String heading = normalizeHeading(line);

        if (RELEVANT_SECTIONS.contains(heading)) {

            return new SectionResult(
                    true,
                    true,
                    sectionPriority(heading),
                    ""
            );
        }

        if (IRRELEVANT_SECTIONS.contains(heading)) {

            return new SectionResult(
                    true,
                    false,
                    0,
                    ""
            );
        }

        /*
         * Handle headings written inline:
         * "Technical Skills: Java, Python, SQL"
         */
        int colonIndex = line.indexOf(':');

        if (colonIndex > 0 && colonIndex < 45) {

            String possibleHeading =
                    normalizeHeading(
                            line.substring(0, colonIndex)
                    );

            String remainingText =
                    line.substring(colonIndex + 1).trim();

            if (RELEVANT_SECTIONS.contains(possibleHeading)) {

                return new SectionResult(
                        true,
                        true,
                        sectionPriority(possibleHeading),
                        remainingText
                );
            }

            if (IRRELEVANT_SECTIONS.contains(possibleHeading)) {

                return new SectionResult(
                        true,
                        false,
                        0,
                        ""
                );
            }
        }

        /*
         * If a short all-uppercase line looks like a heading
         * but is not in our known list, do not use it as evidence.
         */
        if (looksLikeUnknownHeading(line)) {

            return new SectionResult(
                    true,
                    false,
                    0,
                    ""
            );
        }

        return new SectionResult(
                false,
                true,
                1,
                line
        );
    }

    private String normalizeHeading(String line) {

        if (line == null) {
            return "";
        }

        return line
                .replaceAll("^[\\s•▪◦*\\-]+", "")
                .replaceAll("[:\\s]+$", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9 ]", " ")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean looksLikeUnknownHeading(String line) {

        if (line.length() > 45) {
            return false;
        }

        if (line.matches(".*[.!?].*")) {
            return false;
        }

        /*
         * Common headings are usually short and uppercase.
         */
        return line.equals(line.toUpperCase(Locale.ROOT))
                && line.matches("[A-Z0-9 &/()-]+");
    }

    private int sectionPriority(String section) {

        if (section.contains("skill")
                || section.contains("competenc")
                || section.contains("expertise")) {
            return 5;
        }

        if (section.contains("project")
                || section.contains("experience")
                || section.contains("internship")) {
            return 4;
        }

        if (section.contains("summary")
                || section.contains("objective")) {
            return 3;
        }

        if (section.contains("education")
                || section.contains("certification")
                || section.contains("training")
                || section.contains("coursework")
                || section.contains("research")) {
            return 2;
        }

        return 1;
    }

    /*
     * Split evidence by sentence punctuation.
     * Bullets are already separated by cleanResumeText().
     *
     * Example:
     * "Developed backend functionality using Java.
     *  Built REST APIs using Spring Boot."
     *
     * Java evidence:
     * "Developed backend functionality using Java."
     */
    private List<String> splitIntoEvidenceFragments(
            String line
    ) {

        if (line == null || line.isBlank()) {
            return List.of();
        }

        String[] fragments = line.split(
                "(?<=[.!?])\\s+(?=[A-Z0-9])"
        );

        List<String> result = new ArrayList<>();

        for (String fragment : fragments) {

            String cleaned =
                    cleanEvidenceLine(fragment);

            if (!cleaned.isBlank()) {
                result.add(cleaned);
            }
        }

        return result;
    }

    private boolean isUnusableEvidenceLine(String line) {

        if (line == null || line.isBlank()) {
            return true;
        }

        String lower =
                line.toLowerCase(Locale.ROOT);

        /*
         * Reject lines that are only URLs or contact details.
         */
        if (lower.matches(
                ".*(?:https?://|www\\.|@|linkedin\\.com|github\\.com).*"
        )) {
            return true;
        }

        /*
         * Reject likely source-code lines.
         */
        for (Pattern pattern : CODE_PATTERNS) {

            if (pattern.matcher(line).find()) {
                return true;
            }
        }

        /*
         * Avoid using a flattened multi-column line as a single
         * evidence artifact. The whole-text fallback below still
         * recovers controlled skill mentions with short context.
         */
        if (line.length() > 500) {
            return true;
        }

        /*
         * Avoid fragments that are too short to explain
         * the context of a skill mention.
         */
        return line.length() < 3;
    }

    /*
     * Find canonical skills in one evidence fragment.
     * The alias list is longest-first and overlapping
     * matches are discarded.
     */
    private List<SkillMatch> findSkillMatches(
            String evidence
    ) {

        List<SkillMatch> found =
                new ArrayList<>();

        for (SkillAlias alias : SKILL_ALIASES) {

            Matcher matcher =
                    alias.pattern().matcher(evidence);

            while (matcher.find()) {

                SkillMatch candidate =
                        new SkillMatch(
                                alias.canonicalName(),
                                matcher.start(),
                                matcher.end(),
                                matcher.group()
                        );

                boolean overlapsExisting =
                        found.stream().anyMatch(existing ->
                                candidate.start() < existing.end()
                                        && candidate.end() > existing.start()
                        );

                if (!overlapsExisting) {
                    found.add(candidate);
                }
            }
        }

        found.sort(
                Comparator.comparingInt(SkillMatch::start)
        );

        /*
         * Deduplicate canonical skill names within this fragment.
         */
        Map<String, SkillMatch> unique =
                new LinkedHashMap<>();

        for (SkillMatch match : found) {

            unique.putIfAbsent(
                    canonicalKey(match.canonicalName()),
                    match
            );
        }

        return new ArrayList<>(unique.values());
    }

    public String normalizeSkill(String rawSkill) {

        if (rawSkill == null || rawSkill.isBlank()) {
            return null;
        }

        String cleaned = rawSkill
                .replace('\u00A0', ' ')
                .trim()
                .replaceAll("\\s+", " ");

        if (cleaned.isBlank()) {
            return null;
        }

        String canonical = CANONICAL_SKILLS.get(
                cleaned.toLowerCase(Locale.ROOT)
        );

        return canonical != null
                ? canonical
                : toTitleCase(cleaned);
    }

    public String canonicalKey(String rawSkill) {

        String normalized =
                normalizeSkill(rawSkill);

        return normalized == null
                ? ""
                : normalized.toLowerCase(Locale.ROOT);
    }

    /*
     * Use inside a write transaction.
     * Global alias rows are retained because other tables
     * may reference them.
     */
    public Skill resolveCanonicalSkill(
            String rawSkill,
            SkillRepository repository
    ) {

        String canonicalName =
                normalizeSkill(rawSkill);

        if (canonicalName == null) {
            throw new IllegalArgumentException(
                    "Skill name is required"
            );
        }

        List<Skill> allSkills =
                repository.findAll();

        Skill selected = allSkills.stream()
                .filter(skill ->
                        skill.getCanonicalName() != null
                )
                .filter(skill ->
                        canonicalName.equalsIgnoreCase(
                                skill.getCanonicalName()
                        )
                )
                .min(
                        Comparator.comparing(
                                Skill::getId,
                                Comparator.nullsLast(
                                        Comparator.naturalOrder()
                                )
                        )
                )
                .orElse(null);

        if (selected == null) {

            String key =
                    canonicalKey(canonicalName);

            selected = allSkills.stream()
                    .filter(skill ->
                            key.equals(
                                    canonicalKey(
                                            skill.getCanonicalName()
                                    )
                            )
                    )
                    .min(
                            Comparator.comparing(
                                    Skill::getId,
                                    Comparator.nullsLast(
                                            Comparator.naturalOrder()
                                    )
                            )
                    )
                    .orElse(null);
        }

        if (selected == null) {

            return repository.saveAndFlush(
                    Skill.builder()
                            .canonicalName(canonicalName)
                            .build()
            );
        }

        if (!canonicalName.equals(
                selected.getCanonicalName()
        )) {

            selected.setCanonicalName(
                    canonicalName
            );

            return repository.saveAndFlush(
                    selected
            );
        }

        return selected;
    }

    private String toTitleCase(String value) {

        return Arrays.stream(
                        value.split("\\s+")
                )
                .filter(word -> !word.isBlank())
                .map(word ->
                        word.substring(0, 1)
                                .toUpperCase(Locale.ROOT)
                                + word.substring(1)
                                .toLowerCase(Locale.ROOT)
                )
                .collect(Collectors.joining(" "));
    }

    private static Map<String, String> createSkillMap() {

        Map<String, String> skills =
                new LinkedHashMap<>();

        skills.put("java", "Java");
        skills.put("javascript", "JavaScript");
        skills.put("js", "JavaScript");
        skills.put("python", "Python");
        skills.put("sql", "SQL");
        skills.put("html", "HTML");
        skills.put("css", "CSS");

        skills.put("react", "React");
        skills.put("reactjs", "React");
        skills.put("react.js", "React");

        skills.put("spring boot", "Spring Boot");
        skills.put("springboot", "Spring Boot");
        skills.put("spring-boot", "Spring Boot");

        skills.put("spring security", "Spring Security");
        skills.put("springsecurity", "Spring Security");

        skills.put("spring", "Spring");

        skills.put("rest api", "REST API");
        skills.put("rest apis", "REST API");
        skills.put("restful api", "REST API");
        skills.put("restful apis", "REST API");

        skills.put("postgresql", "PostgreSQL");
        skills.put("postgres", "PostgreSQL");
        skills.put("mysql", "MySQL");
        skills.put("mongodb", "MongoDB");

        skills.put("docker", "Docker");
        skills.put("git", "Git");
        skills.put("github", "GitHub");
        skills.put("jwt", "JWT");

        skills.put("machine learning", "Machine Learning");
        skills.put("deep learning", "Deep Learning");
        skills.put("data structures", "Data Structures");
        skills.put("algorithms", "Algorithms");
        skills.put("statistics", "Statistics");

        // Common software, data, cloud and cybersecurity skills.
        skills.put("linux", "Linux");
        skills.put("aws", "Amazon Web Services");
        skills.put("amazon web services", "Amazon Web Services");
        skills.put("aws rds", "Amazon RDS");
        skills.put("amazon rds", "Amazon RDS");
        skills.put("azure", "Microsoft Azure");
        skills.put("microsoft azure", "Microsoft Azure");
        skills.put("cloud computing", "Cloud Computing");
        skills.put("cloud architecture", "Cloud Architecture");
        skills.put("networking", "Networking");
        skills.put("artificial intelligence", "Artificial Intelligence");
        skills.put("generative ai", "Generative AI");
        skills.put("reinforcement learning", "Reinforcement Learning");
        skills.put("data science", "Data Science");
        skills.put("cybersecurity", "Cybersecurity");
        skills.put("cyber security", "Cybersecurity");
        skills.put("ethical hacking", "Ethical Hacking");
        skills.put("penetration testing", "Penetration Testing");
        skills.put("fraud detection", "Fraud Detection");
        skills.put("internet of things", "Internet of Things");
        skills.put("iot", "Internet of Things");
        skills.put("aws iot", "AWS IoT");
        skills.put("pandas", "Pandas");
        skills.put("tableau", "Tableau");
        skills.put("flask", "Flask");
        skills.put("django", "Django");
        skills.put("bootstrap", "Bootstrap");
        skills.put("dbms", "DBMS");
        skills.put("rdbms", "RDBMS");
        skills.put("software development", "Software Development");
        skills.put("automation", "Automation");
        skills.put("uipath", "UiPath");
        skills.put("process mining", "Process Mining");
        skills.put("data analysis", "Data Analysis");
        skills.put("data visualization", "Data Visualization");
        skills.put("information security", "Information Security");
        skills.put("security", "Security");

        return Collections.unmodifiableMap(skills);
    }

    private static List<SkillAlias> createSkillAliases() {

        List<SkillAlias> aliases =
                new ArrayList<>();

        for (Map.Entry<String, String> entry
                : CANONICAL_SKILLS.entrySet()) {

            String alias =
                    entry.getKey();

            String canonical =
                    entry.getValue();

            Pattern pattern =
                    Pattern.compile(
                            "(?<![\\p{L}\\p{N}_])"
                                    + Pattern.quote(alias)
                                    + "(?![\\p{L}\\p{N}_])",
                            Pattern.CASE_INSENSITIVE
                                    | Pattern.UNICODE_CASE
                    );

            aliases.add(
                    new SkillAlias(
                            alias,
                            canonical,
                            pattern
                    )
            );
        }

        /*
         * Longer aliases first.
         */
        aliases.sort(
                Comparator.comparingInt(
                        (SkillAlias alias) ->
                                alias.alias().length()
                ).reversed()
        );

        return Collections.unmodifiableList(
                aliases
        );
    }

    private record SkillAlias(
            String alias,
            String canonicalName,
            Pattern pattern
    ) {
    }

    private record SkillMatch(
            String canonicalName,
            int start,
            int end,
            String matchedText
    ) {
    }

    private record SectionResult(
            boolean headingFound,
            boolean relevant,
            int priority,
            String remainingText
    ) {
    }

    private record EvidenceCandidate(
            ExtractedSkill skill,
            int sectionPriority,
            int evidenceLength
    ) {

        private boolean isBetterThan(
                EvidenceCandidate existing
        ) {

            if (this.sectionPriority
                    != existing.sectionPriority) {

                return this.sectionPriority
                        > existing.sectionPriority;
            }

            /*
             * Prefer a concise, meaningful sentence or bullet
             * over a very long extracted line.
             */
            return this.evidenceLength
                    < existing.evidenceLength;
        }
    }

    public record ExtractedSkill(
            String name,
            String source,
            Double confidence,
            String evidenceText
    ) {
    }
}
