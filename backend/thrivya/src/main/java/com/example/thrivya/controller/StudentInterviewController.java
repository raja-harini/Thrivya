package com.example.thrivya.controller;
import com.example.thrivya.service.StudentInterviewService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.*;
@RestController @RequestMapping("/api/student/interviews") @RequiredArgsConstructor
public class StudentInterviewController {
    private final StudentInterviewService service;
    @GetMapping("/schedules") public List<Map<String,Object>> schedules(Authentication a){return service.schedules(a.getName());}
    @GetMapping("/feedback") public List<Map<String,Object>> feedback(Authentication a){return service.feedback(a.getName());}
}
