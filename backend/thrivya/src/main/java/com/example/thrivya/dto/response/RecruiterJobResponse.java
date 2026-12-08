package com.example.thrivya.dto.response;

import com.example.thrivya.model.JobDescription;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;

public record RecruiterJobResponse(
        Long id, String companyName, String title, String description,
        List<String> requiredSkills, List<String> preferredSkills,
        String experienceLevel, String status, Instant createdAt
) {
    public static RecruiterJobResponse from(JobDescription job) {
        return new RecruiterJobResponse(job.getId(), job.getCompanyName(), job.getTitle(), job.getDescription(),
                split(job.getRequiredSkillsText()), split(job.getPreferredSkillsText()),
                job.getExperienceLevel(), job.getStatus(), job.getCreatedAt());
    }
    private static List<String> split(String text) {
        if (text == null || text.isBlank()) return List.of();
        return Arrays.stream(text.split("\\s*[,;\\n]\\s*"))
                .filter(s -> !s.isBlank()).distinct().toList();
    }
}
