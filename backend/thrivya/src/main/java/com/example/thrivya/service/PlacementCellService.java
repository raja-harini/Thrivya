package com.example.thrivya.service;

import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor
public class PlacementCellService {
    private final EvidenceAccessService access;
    private final StudentGroupRepository groupRepository;
    private final StudentGroupMemberRepository memberRepository;
    private final CareerProfileRepository profileRepository;
    private final SkillGapRepository gapRepository;
    private final UserRepository userRepository;
    private final StudentProfileRepository studentProfileRepository;

    @Transactional
    public Map<String,Object> createGroup(String email, Map<String,Object> request) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        if (owner.getOrganizationName()==null || owner.getOrganizationName().isBlank())
            throw error(HttpStatus.FORBIDDEN,"Your placement account must be linked to a college organization");
        String name=Objects.toString(request.get("name"), null);
        if(name==null || name.isBlank()) throw error(HttpStatus.BAD_REQUEST,"Group name is required");
        Object rawDepartments = request.getOrDefault("departments", request.get("department"));
        List<String> departments = parseDepartments(rawDepartments);
        if(departments.isEmpty()) throw error(HttpStatus.BAD_REQUEST,"Select at least one department");
        StudentGroup group = StudentGroup.builder()
                .name(name.trim())
                .department(String.join(", ", departments))
                .departments(new ArrayList<>(departments))
                .academicYear(trim(Objects.toString(request.get("academicYear"), null)))
                .createdBy(owner)
                .build();
        // Flush here so a schema/constraint problem is reported at this operation,
        // rather than surfacing later while serializing the response.
        group = groupRepository.saveAndFlush(group);
        Object rawIds=request.get("studentIds");
        if(rawIds instanceof Collection<?> ids) {
            for(Object rawId: ids) {
                Long studentId;
                try { studentId=Long.valueOf(rawId.toString()); } catch(Exception ex) { throw error(HttpStatus.BAD_REQUEST,"Invalid student selection"); }
                User student=access.requireStudent(studentId);
                if(!owner.getOrganizationName().equalsIgnoreCase(student.getOrganizationName()))
                    throw error(HttpStatus.FORBIDDEN,"You can only add students from your college organization");
                StudentProfile studentProfile=studentProfileRepository.findByUser_Id(studentId)
                        .orElseThrow(() -> error(HttpStatus.BAD_REQUEST,"Selected student profile is incomplete"));
                if(departments.stream().noneMatch(d -> d.equalsIgnoreCase(studentProfile.getDepartment())))
                    throw error(HttpStatus.BAD_REQUEST,"Selected student department is not included in this group");
                if(!memberRepository.existsByGroup_IdAndStudent_Id(group.getId(),studentId))
                    memberRepository.save(StudentGroupMember.builder().group(group).student(student).build());
            }
        }
        return groupSummary(group);
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> listGroups(String email) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        if (owner.getOrganizationName()==null || owner.getOrganizationName().isBlank()) return List.of();
        return groupRepository.findAllByCreatedBy_OrganizationNameIgnoreCaseOrderByCreatedAtDesc(owner.getOrganizationName()).stream().map(this::groupSummary).toList();
    }

    @Transactional(readOnly=true)
    public Map<String,Object> groupDetails(String email,Long groupId){
        User owner=access.requireActor(email,"PLACEMENT_CELL");StudentGroup group=requireGroup(groupId,owner.getId());
        List<Map<String,Object>> students=memberRepository.findAllByGroup_IdOrderByAddedAtDesc(groupId).stream().map(m->{Map<String,Object> row=new LinkedHashMap<>();User student=m.getStudent();StudentProfile sp=studentProfileRepository.findByUser_Id(student.getId()).orElse(null);row.put("studentId",student.getId());row.put("studentName",student.getUserName());row.put("department",sp==null?null:sp.getDepartment());row.put("placementStatus",sp==null?null:sp.getPlacementStatus());row.put("addedAt",m.getAddedAt());return row;}).toList();
        Map<String,Object> result=new LinkedHashMap<>(groupSummary(group));result.put("students",students);return result;
    }

    @Transactional
    public Map<String,Object> addStudent(String email, Long groupId, Long studentId) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        StudentGroup group=requireGroup(groupId,owner.getId());
        User student=access.requireStudent(studentId);
        if (owner.getOrganizationName()==null || !owner.getOrganizationName().equalsIgnoreCase(student.getOrganizationName()))
            throw error(HttpStatus.FORBIDDEN,"You can only add students from your college organization");
        StudentProfile studentProfile=studentProfileRepository.findByUser_Id(studentId)
                .orElseThrow(() -> error(HttpStatus.BAD_REQUEST,"Student profile is incomplete"));
        if (group.getDepartments()!=null && !group.getDepartments().isEmpty() && group.getDepartments().stream().noneMatch(d -> d.equalsIgnoreCase(studentProfile.getDepartment())))
            throw error(HttpStatus.BAD_REQUEST,"Student department is not included in this group");
        if(memberRepository.existsByGroup_IdAndStudent_Id(groupId,studentId)) throw error(HttpStatus.CONFLICT,"Student is already in this group");
        memberRepository.save(StudentGroupMember.builder().group(group).student(student).build());
        return Map.of("groupId",groupId,"studentId",studentId,"studentName",student.getUserName(),"status","ADDED");
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> availableStudents(String email, String departmentsText, String placementStatus) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        if(owner.getOrganizationName()==null || owner.getOrganizationName().isBlank()) throw error(HttpStatus.FORBIDDEN,"Your placement account must have a college organization");
        List<String> departments=departmentsText==null?List.of():Arrays.stream(departmentsText.split("[,;]")).map(String::trim).filter(v->!v.isBlank()).toList();
        if(departments.isEmpty()) return List.of();
        return studentProfileRepository.findAllByUser_OrganizationNameIgnoreCaseOrderByUser_UserNameAsc(owner.getOrganizationName())
                .stream().filter(sp->departments.stream().anyMatch(d->d.equalsIgnoreCase(sp.getDepartment())))
                .filter(sp->placementStatus==null || placementStatus.isBlank() || placementStatus.equalsIgnoreCase(sp.getPlacementStatus()))
                .map(sp->{User u=sp.getUser();Map<String,Object> row=new LinkedHashMap<>();row.put("id",u.getId());row.put("name",u.getUserName());row.put("department",sp.getDepartment());row.put("placementStatus",sp.getPlacementStatus());return row;})
                .toList();
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> eligibleStudents(String email, Long groupId, String department, String placementStatus) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        StudentGroup group=requireGroup(groupId,owner.getId());
        List<String> departments=group.getDepartments()==null?List.of():group.getDepartments();
        return studentProfileRepository.findAllByUser_OrganizationNameIgnoreCaseOrderByUser_UserNameAsc(owner.getOrganizationName())
                .stream()
                .filter(sp -> departments.isEmpty() || departments.stream().anyMatch(d -> d.equalsIgnoreCase(sp.getDepartment())))
                .filter(sp -> department==null || department.isBlank() || department.equalsIgnoreCase(sp.getDepartment()))
                .filter(sp -> placementStatus==null || placementStatus.isBlank() || placementStatus.equalsIgnoreCase(sp.getPlacementStatus()))
                .filter(sp -> !memberRepository.existsByGroup_IdAndStudent_Id(groupId,sp.getUser().getId()))
                .map(sp -> { User u=sp.getUser(); Map<String,Object> row=new LinkedHashMap<>(); row.put("id",u.getId()); row.put("name",u.getUserName()); row.put("department",sp.getDepartment()); row.put("placementStatus",sp.getPlacementStatus()); return row; })
                .toList();
    }

    @Transactional
    public void removeStudent(String email, Long groupId, Long studentId) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        requireGroup(groupId,owner.getId());
        if(!memberRepository.existsByGroup_IdAndStudent_Id(groupId,studentId)) throw error(HttpStatus.NOT_FOUND,"Student is not a member of this group");
        memberRepository.deleteByGroup_IdAndStudent_Id(groupId,studentId);
    }

    @Transactional
    public Map<String,Object> joinByLink(String email, String token) {
        User student=access.requireActor(email,"STUDENT");
        StudentGroup group=groupRepository.findByJoinToken(token).orElseThrow(() -> error(HttpStatus.NOT_FOUND,"Group link is invalid or expired"));
        if(student.getOrganizationName()==null || !student.getOrganizationName().equalsIgnoreCase(group.getCreatedBy().getOrganizationName()))
            throw error(HttpStatus.FORBIDDEN,"This group link is only available to registered students from the same college");
        StudentProfile studentProfile=studentProfileRepository.findByUser_Id(student.getId())
                .orElseThrow(() -> error(HttpStatus.FORBIDDEN,"Your student profile is incomplete"));
        if(group.getDepartments()!=null && !group.getDepartments().isEmpty() && group.getDepartments().stream().noneMatch(d -> d.equalsIgnoreCase(studentProfile.getDepartment())))
            throw error(HttpStatus.FORBIDDEN,"Your department is not included in this placement group");
        if(memberRepository.existsByGroup_IdAndStudent_Id(group.getId(),student.getId()))
            throw error(HttpStatus.CONFLICT,"You are already a member of this group");
        memberRepository.save(StudentGroupMember.builder().group(group).student(student).build());
        return Map.of("groupId",group.getId(),"groupName",group.getName(),"status","JOINED");
    }

    @Transactional(readOnly=true)
    public Map<String,Object> analytics(String email, Long groupId) {
        User owner=access.requireActor(email,"PLACEMENT_CELL");
        StudentGroup group=requireGroup(groupId,owner.getId());
        List<StudentGroupMember> members=memberRepository.findAllByGroup_IdOrderByAddedAtDesc(groupId);
        List<Map<String,Object>> students=new ArrayList<>();
        Map<String,List<Double>> gapsBySkill=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        Map<String,Integer> skillCounts=new TreeMap<>(String.CASE_INSENSITIVE_ORDER);
        int analyzed=0;
        for(StudentGroupMember member:members){
            User student=member.getStudent();
            CareerProfile profile=profileRepository.findByUserIdWithSelectedRole(student.getId()).orElse(null);
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("studentId",student.getId()); row.put("studentName",student.getUserName());
            row.put("email",student.getEmail());
            if(profile==null || profile.getSelectedRole()==null){ row.put("targetRole",profile==null?null:profile.getDesiredRole()); row.put("analysisAvailable",false); }
            else {
                row.put("targetRole",profile.getSelectedRole().getTitle());
                SkillGap latest=gapRepository.findTopByProfileIdAndRoleIdOrderByAnalysisVersionDesc(profile.getId(),profile.getSelectedRole().getId()).orElse(null);
                if(latest==null){ row.put("analysisAvailable",false); }
                else {
                    row.put("analysisAvailable",true); analyzed++;
                    List<SkillGap> gaps=gapRepository.findAllByProfileIdAndRoleIdAndAnalysisVersionOrderByGapPercentageDescPriorityLevelAsc(profile.getId(),profile.getSelectedRole().getId(),latest.getAnalysisVersion());
                    row.put("skillsAnalyzed",gaps.size());
                    for(SkillGap gap:gaps){ String skill=gap.getSkill().getCanonicalName(); gapsBySkill.computeIfAbsent(skill,k->new ArrayList<>()).add(gap.getGapPercentage()); skillCounts.merge(skill,1,Integer::sum); }
                }
            }
            students.add(row);
        }
        List<Map<String,Object>> aggregate=gapsBySkill.entrySet().stream().map(e->{ double avg=e.getValue().stream().mapToDouble(Double::doubleValue).average().orElse(0); Map<String,Object> x=new LinkedHashMap<>(); x.put("skill",e.getKey()); x.put("averageGapPercentage",Math.round(avg*10.0)/10.0); x.put("studentsWithThisRequirement",skillCounts.get(e.getKey())); x.put("studentsWithHighGap",e.getValue().stream().filter(v->v>=50).count()); return x; }).sorted((a,b)->Double.compare((Double)b.get("averageGapPercentage"),(Double)a.get("averageGapPercentage"))).toList();
        Map<String,Object> result=new LinkedHashMap<>(); result.put("group",groupSummary(group)); result.put("studentCount",members.size()); result.put("studentsWithRoleAnalysis",analyzed); result.put("students",students); result.put("aggregateSkillGaps",aggregate); result.put("interpretation","Aggregates use each student's latest saved skill-gap analysis for their selected role. These are planning indicators, not verified proficiency or employability scores."); return result;
    }

    private StudentGroup requireGroup(Long id,Long ownerId){
        User owner=userRepository.findById(ownerId).orElseThrow(()->error(HttpStatus.UNAUTHORIZED,"Placement account not found"));
        if(owner.getOrganizationName()==null) throw error(HttpStatus.FORBIDDEN,"Placement account must have a college organization");
        return groupRepository.findByIdAndCreatedBy_OrganizationNameIgnoreCase(id,owner.getOrganizationName()).orElseThrow(()->error(HttpStatus.NOT_FOUND,"Group not found"));
    }
    private Map<String,Object> groupSummary(StudentGroup g){ Map<String,Object> m=new LinkedHashMap<>(); m.put("id",g.getId());m.put("name",g.getName());m.put("department",g.getDepartment());m.put("departments",g.getDepartments()==null?List.of():g.getDepartments());m.put("academicYear",g.getAcademicYear());m.put("studentCount",memberRepository.countByGroup_Id(g.getId()));m.put("createdAt",g.getCreatedAt());m.put("joinToken",g.getJoinToken());return m; }
    private static List<String> parseDepartments(Object raw) {
        if (raw == null) return List.of();
        Collection<?> values = raw instanceof Collection<?> collection
                ? collection : List.of(raw.toString().split("[,;]"));
        LinkedHashMap<String, String> unique = new LinkedHashMap<>();
        for (Object value : values) {
            if (value == null) continue;
            String department = value.toString().trim();
            if (!department.isBlank()) unique.putIfAbsent(department.toLowerCase(Locale.ROOT), department);
        }
        return new ArrayList<>(unique.values());
    }

    private static String trim(String s){return s==null||s.isBlank()?null:s.trim();}
    private static ResponseStatusException error(HttpStatus status,String message){return new ResponseStatusException(status,message);}
}
