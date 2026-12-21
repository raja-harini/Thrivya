package com.example.thrivya.dto.response;

import java.util.List;
import java.util.Map;

public record CandidateMatchResponse(
        Long shareId,
        String candidateName,
        String targetRole,
        double matchPercentage,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> matchedPreferredSkills,
        List<String> missingPreferredSkills,
        String accessStatus,
        int evidenceArtifactCount,
        List<String> reviewedSupportedSkills,
        List<String> evidenceReviewOutcomes,
        boolean evidenceShared,
        boolean reviewResultsShared,
        List<Map<String, Object>> assignedInterviewers
) {
    public CandidateMatchResponse(
            Long shareId,
            String candidateName,
            String targetRole,
            double matchPercentage,
            List<String> matchedSkills,
            List<String> missingSkills,
            String accessStatus
    ) {
        this(shareId, candidateName, targetRole, matchPercentage, matchedSkills,
                missingSkills, List.of(), List.of(), accessStatus, 0, List.of(), List.of(),
                false, false, List.of());
    }
}
