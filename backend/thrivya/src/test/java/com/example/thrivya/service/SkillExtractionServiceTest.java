package com.example.thrivya.service;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillExtractionServiceTest {

    @Test
    void extractsSkillsFromFlattenedLongPdfText() {
        SkillExtractionService service = new SkillExtractionService();

        String flattenedText =
                "Resume summary and project experience ".repeat(30)
                        + "Technical Skills: Java, Python, SQL, "
                        + "Spring Boot, REST API, Docker";

        var extracted = service.extractFromResumeText(flattenedText);

        Set<String> names = extracted.stream()
                .map(SkillExtractionService.ExtractedSkill::name)
                .collect(Collectors.toSet());

        assertTrue(names.contains("Java"));
        assertTrue(names.contains("Python"));
        assertTrue(names.contains("SQL"));
        assertTrue(names.contains("Spring Boot"));
        assertTrue(names.contains("REST API"));
        assertTrue(names.contains("Docker"));
    }
}
