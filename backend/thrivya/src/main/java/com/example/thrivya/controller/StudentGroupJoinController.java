package com.example.thrivya.controller;

import com.example.thrivya.service.PlacementCellService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

@RestController
@RequestMapping("/api/student/groups")
@RequiredArgsConstructor
public class StudentGroupJoinController {
    private final PlacementCellService service;

    @PostMapping("/join/{token}")
    public Map<String,Object> join(Authentication authentication, @PathVariable String token) {
        return service.joinByLink(authentication.getName(), token);
    }
}
