package com.example.thrivya.dto.response;

import java.util.List;

public record CandidateMatchResultsResponse(
        List<CandidateMatchResponse> exactMatches,
        List<CandidateMatchResponse> partialMatches
) {}
