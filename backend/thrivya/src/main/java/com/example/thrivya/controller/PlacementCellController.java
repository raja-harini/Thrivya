package com.example.thrivya.controller;

import com.example.thrivya.service.PlacementCellService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.security.core.Authentication;
import java.util.*;

@RestController @RequestMapping("/api/placement") @RequiredArgsConstructor
public class PlacementCellController {
    private final PlacementCellService service;
    @GetMapping("/dashboard") public Map<String,Object> dashboard(Authentication a){return Map.of("role","PLACEMENT_CELL","title","Placement Cell Dashboard","message","Placement cell dashboard accessed","email",a.getName());}
    @PostMapping("/groups") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> createGroup(Authentication a,@RequestBody Map<String,Object> body){return service.createGroup(a.getName(),body);}
    @GetMapping("/groups") public List<Map<String,Object>> groups(Authentication a){return service.listGroups(a.getName());}
    @GetMapping("/groups/{groupId}") public Map<String,Object> groupDetails(Authentication a,@PathVariable Long groupId){return service.groupDetails(a.getName(),groupId);}
    @GetMapping("/students") public List<Map<String,Object>> availableStudents(Authentication a,@RequestParam(required=false) String departments,@RequestParam(required=false) String placementStatus){return service.availableStudents(a.getName(),departments,placementStatus);}
    @GetMapping("/groups/{groupId}/eligible-students") public List<Map<String,Object>> eligibleStudents(Authentication a,@PathVariable Long groupId,@RequestParam(required=false) String department,@RequestParam(required=false) String placementStatus){return service.eligibleStudents(a.getName(),groupId,department,placementStatus);}
    @PostMapping("/groups/{groupId}/students/{studentId}") @ResponseStatus(HttpStatus.CREATED) public Map<String,Object> addStudent(Authentication a,@PathVariable Long groupId,@PathVariable Long studentId){return service.addStudent(a.getName(),groupId,studentId);}
    @DeleteMapping("/groups/{groupId}/students/{studentId}") @ResponseStatus(HttpStatus.NO_CONTENT) public void removeStudent(Authentication a,@PathVariable Long groupId,@PathVariable Long studentId){service.removeStudent(a.getName(),groupId,studentId);}
    @GetMapping("/groups/{groupId}/analytics") public Map<String,Object> analytics(Authentication a,@PathVariable Long groupId){return service.analytics(a.getName(),groupId);}
}
