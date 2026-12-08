package com.example.thrivya.controller;

import com.example.thrivya.dto.request.SubmitInterviewFeedbackRequest;
import com.example.thrivya.service.InterviewerService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.*;

@RestController @RequestMapping("/api/interviewer") @RequiredArgsConstructor
public class InterviewerController {
    private final InterviewerService interviewerService;
    @GetMapping("/dashboard") public Map<String,Object> dashboard(Authentication a){return Map.of("role","TECH_INTERVIEWER","title","Technical Interviewer Dashboard","message","Technical interviewer dashboard accessed","email",a.getName());}
    @PostMapping("/candidates/{studentId}/schedule") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> schedule(Authentication a,@PathVariable Long studentId,@RequestBody Map<String,Object> body){return interviewerService.schedule(a.getName(),studentId,body);}
    @GetMapping("/assignments") public List<Map<String,Object>> assignments(Authentication a){return interviewerService.assignedCandidates(a.getName());}
    @GetMapping("/candidates/{studentId}") public Map<String,Object> candidate(Authentication a,@PathVariable Long studentId){return interviewerService.candidate(a.getName(),studentId);}
    @GetMapping("/candidates/{studentId}/questions") public List<Map<String,Object>> questions(Authentication a,@PathVariable Long studentId){return interviewerService.questions(a.getName(),studentId);}
    @PostMapping("/candidates/{studentId}/feedback") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> feedback(Authentication a,@PathVariable Long studentId,@Valid @RequestBody SubmitInterviewFeedbackRequest request){return interviewerService.saveFeedback(a.getName(),studentId,request);}
}
