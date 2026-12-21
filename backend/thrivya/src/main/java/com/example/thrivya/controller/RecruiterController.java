package com.example.thrivya.controller;

import com.example.thrivya.dto.request.CreateJobRequest;
import com.example.thrivya.dto.request.JobSkillPreviewRequest;
import com.example.thrivya.dto.response.CandidateMatchResultsResponse;
import com.example.thrivya.dto.response.RecruiterJobResponse;
import com.example.thrivya.service.RecruiterService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/recruiter")
@RequiredArgsConstructor
public class RecruiterController {
    private final RecruiterService recruiterService;

    @GetMapping("/dashboard")
    public Map<String, Object> dashboard(Authentication authentication) {
        return Map.of("role", "RECRUITER", "title", "Recruiter Dashboard",
                "message", "Recruiter dashboard accessed", "email", authentication.getName());
    }

    @PostMapping("/jobs/skills/preview")
    public Map<String, Object> previewJobSkills(Authentication authentication,
                                                @Valid @RequestBody JobSkillPreviewRequest request) {
        return recruiterService.previewJobSkills(authentication.getName(), request);
    }

    @PostMapping("/jobs")
    public RecruiterJobResponse createJob(Authentication authentication,
                                          @Valid @RequestBody CreateJobRequest request) {
        return recruiterService.createJob(authentication.getName(), request);
    }

    @GetMapping("/jobs")
    public List<RecruiterJobResponse> getJobs(Authentication authentication) {
        return recruiterService.getJobs(authentication.getName());
    }

    @GetMapping("/jobs/{jobId}/interviewers")
    public List<Map<String,Object>> interviewers(Authentication a,@PathVariable Long jobId,@RequestParam(required=false) String department){return recruiterService.interviewersForJob(a.getName(),jobId,department);}

    @PostMapping("/jobs/{jobId}/matches/{shareId}/assign-interviewer")
    @org.springframework.web.bind.annotation.ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> assignInterviewer(Authentication a,@PathVariable Long jobId,@PathVariable Long shareId,@RequestBody Map<String,Long> body){return recruiterService.assignInterviewer(a.getName(),jobId,shareId,body.get("interviewerId"));}

    @DeleteMapping("/jobs/{jobId}/matches/{shareId}/assignments/{assignmentId}")
    public Map<String,Object> revokeInterviewer(Authentication a,
                                                @PathVariable Long jobId,
                                                @PathVariable Long shareId,
                                                @PathVariable Long assignmentId) {
        return recruiterService.revokeInterviewer(a.getName(), jobId, shareId, assignmentId);
    }

    @GetMapping("/jobs/{jobId}/matches")
    public CandidateMatchResultsResponse getMatches(Authentication authentication,
                                                    @PathVariable Long jobId,
                                                    @RequestParam(name = "minMatchPercentage", required = false) Double minMatchPercentage,
                                                    @RequestParam(name = "minEvidenceArtifacts", required = false) Integer minEvidenceArtifacts,
                                                    @RequestParam(name = "requiredEvidenceOutcome", required = false) String requiredEvidenceOutcome) {
        return recruiterService.findMatches(authentication.getName(), jobId, minMatchPercentage, minEvidenceArtifacts, requiredEvidenceOutcome);
    }
}
