package com.example.thrivya.service;

import com.example.thrivya.dto.request.SubmitInterviewFeedbackRequest;
import com.example.thrivya.model.*;
import com.example.thrivya.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service @RequiredArgsConstructor
public class InterviewerService {
    private final EvidenceAccessService access;
    private final CareerProfileRepository profileRepository;
    private final SkillClaimRepository claimRepository;
    private final EvidenceArtifactRepository artifactRepository;
    private final EvidenceReviewRepository reviewRepository;
    private final InterviewFeedbackRepository feedbackRepository;
    private final UserRepository userRepository;
    private final StudentProjectRepository studentProjectRepository;
    private final InterviewScheduleRepository scheduleRepository;
    private final SkillGapRepository skillGapRepository;
    private final ResumeRepository resumeRepository;


    @Transactional
    public Map<String,Object> schedule(String email,Long studentId,Map<String,Object> request){
        User interviewer=access.requireActor(email,"TECH_INTERVIEWER");
        access.requireReviewerAssignment(interviewer,studentId);
        User student=access.requireStudent(studentId);

        final java.time.Instant startsAt;
        final int duration;
        final String mode;
        final String meetingLink;
        final String notes;
        try {
            startsAt=java.time.Instant.parse(String.valueOf(request.get("startsAt")));
            duration=Integer.parseInt(String.valueOf(request.get("durationMinutes")));
            mode=String.valueOf(request.getOrDefault("meetingMode","ONLINE")).toUpperCase(Locale.ROOT);
            Object rawLink=request.get("meetingLink");
            Object rawNotes=request.get("notes");
            meetingLink=rawLink==null?null:rawLink.toString().trim();
            notes=rawNotes==null?null:rawNotes.toString().trim();
            if(!startsAt.isAfter(java.time.Instant.now()) || duration<15 || duration>240
                    || !Set.of("ONLINE","IN_PERSON","PHONE").contains(mode)
                    || (meetingLink!=null && meetingLink.length()>1000)
                    || (notes!=null && notes.length()>10000)) {
                throw new IllegalArgumentException();
            }
        } catch(Exception ex) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.BAD_REQUEST,
                    "Provide a future ISO-8601 start time, duration from 15 to 240 minutes, a valid meeting mode, and notes/link within the allowed length");
        }

        java.time.Instant endsAt=startsAt.plus(java.time.Duration.ofMinutes(duration));
        boolean interviewerBusy=InterviewScheduleConflictChecker.hasConflict(
                scheduleRepository.findAllByInterviewer_IdOrderByStartsAtDesc(interviewer.getId()),startsAt,endsAt);
        boolean studentBusy=InterviewScheduleConflictChecker.hasConflict(
                scheduleRepository.findAllByStudent_IdOrderByStartsAtDesc(studentId),startsAt,endsAt);
        if(interviewerBusy || studentBusy) {
            throw new org.springframework.web.server.ResponseStatusException(
                    org.springframework.http.HttpStatus.CONFLICT,
                    interviewerBusy
                            ? "This interviewer already has an interview scheduled during the selected time"
                            : "This student already has an interview scheduled during the selected time");
        }

        InterviewSchedule saved=scheduleRepository.save(InterviewSchedule.builder()
                .student(student).interviewer(interviewer).startsAt(startsAt)
                .durationMinutes(duration).meetingMode(mode).meetingLink(meetingLink)
                .notes(notes).build());
        Map<String,Object> out=new LinkedHashMap<>();
        out.put("id",saved.getId());out.put("studentId",studentId);out.put("startsAt",saved.getStartsAt());
        out.put("durationMinutes",duration);out.put("meetingMode",mode);out.put("meetingLink",saved.getMeetingLink());
        out.put("status",saved.getStatus());
        return out;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> assignedCandidates(String email) {
        User interviewer=access.requireActor(email,"TECH_INTERVIEWER");
        List<Map<String,Object>> result=new ArrayList<>();
        for(Long studentId:access.assignedStudentIds(interviewer)) {
            User student=access.requireStudent(studentId);
            CareerProfile profile=profileRepository.findByUserIdWithSelectedRole(studentId).orElse(null);
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("studentId",studentId); row.put("studentName",student.getUserName());
            row.put("targetRole",profile==null?null:(profile.getSelectedRole()!=null?profile.getSelectedRole().getTitle():profile.getDesiredRole()));
            result.add(row);
        }
        return result;
    }

    @Transactional(readOnly=true)
    public Map<String,Object> candidate(String email,Long studentId){
        User interviewer=access.requireActor(email,"TECH_INTERVIEWER");
        access.requireReviewerAssignment(interviewer,studentId);
        User student=access.requireStudent(studentId);
        CareerProfile profile=profileRepository.findByUserIdWithSelectedRole(studentId).orElse(null);
        List<SkillClaim> claims=claimRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(studentId);
        Set<Long> superseded=new HashSet<>();
        claims.stream().filter(c->c.getSupersedesClaim()!=null).forEach(c->superseded.add(c.getSupersedesClaim().getId()));
        List<Map<String,Object>> skillRows=new ArrayList<>();
        LinkedHashSet<String> uniqueSkills=new LinkedHashSet<>();
        for(SkillClaim claim:claims){
            if(superseded.contains(claim.getId())) continue;
            String skill=claim.getSkill().getCanonicalName();
            uniqueSkills.add(skill);
            List<EvidenceArtifact> artifacts=artifactRepository.findAllByClaim_IdOrderBySubmittedAtDescIdDesc(claim.getId());
            List<Map<String,Object>> artifactRows=new ArrayList<>();
            for(EvidenceArtifact artifact:artifacts){
                if(artifactRepository.existsBySupersedesArtifact_Id(artifact.getId())) continue;
                EvidenceReview latest=reviewRepository.findFirstByArtifact_IdOrderByReviewedAtDescIdDesc(artifact.getId()).orElse(null);
                Map<String,Object> ar=new LinkedHashMap<>();
                ar.put("artifactId",artifact.getId()); ar.put("type",artifact.getArtifactType());
                ar.put("description",artifact.getArtifactDescription()); ar.put("contribution",artifact.getClaimedContribution());
                ar.put("externalUrl",artifact.getExternalUrl()); ar.put("locator",artifact.getArtifactLocator());
                ar.put("reviewOutcome",latest==null?"NOT_REVIEWED":latest.getOutcome().name());
                ar.put("reviewScope",latest==null?null:latest.getSupportedScope());
                ar.put("reviewLimitations",latest==null?null:latest.getLimitations());
                artifactRows.add(ar);
            }
            Map<String,Object> row=new LinkedHashMap<>();
            row.put("claimId",claim.getId()); row.put("skill",skill); row.put("claimText",claim.getClaimText());
            row.put("sourceType",claim.getSourceType()); row.put("artifacts",artifactRows); skillRows.add(row);
        }
        List<StudentProject> projects=studentProjectRepository.findAllByUserIdOrderByCreatedAtDesc(studentId);
        List<Map<String,Object>> projectRows=projects.stream().map(p->{
            Map<String,Object> pm=new LinkedHashMap<>(); pm.put("projectId",p.getId()); pm.put("title",p.getTitle());
            pm.put("description",p.getStudentDescription()); pm.put("evidence",p.getEvidenceText());
            pm.put("repositoryUrl",p.getGithubUrl()); pm.put("demoUrl",p.getLiveDemoUrl());
            pm.put("status",p.getStatus()==null?null:p.getStatus().name()); return pm;
        }).toList();

        Map<String,Object> intelligence=new LinkedHashMap<>();
        intelligence.put("targetRole",profile==null?null:(profile.getSelectedRole()!=null?profile.getSelectedRole().getTitle():profile.getDesiredRole()));
        intelligence.put("inputMode",profile==null||profile.getInputMode()==null?null:profile.getInputMode().name());
        intelligence.put("lastUpdated",profile==null?null:profile.getUpdatedAt());
        intelligence.put("skillCount",uniqueSkills.size());
        intelligence.put("skills",new ArrayList<>(uniqueSkills));
        intelligence.put("projectCount",projectRows.size());
        intelligence.put("projects",projectRows);
        if(profile!=null && profile.getSelectedRole()!=null){
            SkillGap latest=skillGapRepository.findTopByProfileIdAndRoleIdOrderByAnalysisVersionDesc(profile.getId(),profile.getSelectedRole().getId()).orElse(null);
            if(latest!=null){
                List<SkillGap> gaps=skillGapRepository.findAllByProfileIdAndRoleIdAndAnalysisVersionOrderByGapPercentageDescPriorityLevelAsc(profile.getId(),profile.getSelectedRole().getId(),latest.getAnalysisVersion());
                intelligence.put("skillGaps",gaps.stream().map(g->{
                    Map<String,Object> gm=new LinkedHashMap<>(); gm.put("skill",g.getSkill().getCanonicalName());
                    gm.put("gapPercentage",g.getGapPercentage()); gm.put("currentLevel",g.getCurrentLevel());
                    gm.put("targetLevel",g.getTargetLevel()); gm.put("priority",g.getPriorityLevel()); gm.put("status",g.getStatus()); gm.put("rationale",g.getRationale()); return gm;
                }).toList());
            } else intelligence.put("skillGaps",List.of());
        } else intelligence.put("skillGaps",List.of());
        Resume activeResume=resumeRepository.findFirstByUserIdAndActiveTrueOrderByVersionNumberDesc(studentId).orElse(null);
        Map<String,Object> resumeInfo=new LinkedHashMap<>();
        if(activeResume!=null){resumeInfo.put("version",activeResume.getVersionNumber());resumeInfo.put("fileName",activeResume.getOriginalFileName());resumeInfo.put("uploadedAt",activeResume.getUploadedAt());}
        intelligence.put("activeResume",activeResume==null?null:resumeInfo);

        Map<String,Object> result=new LinkedHashMap<>();
        result.put("studentId",student.getId()); result.put("studentName",student.getUserName());
        result.put("targetRole",intelligence.get("targetRole")); result.put("careerIntelligence",intelligence);
        result.put("skillsAndEvidence",skillRows); result.put("projects",projectRows);
        result.put("feedbackHistory",feedbackRepository.findAllByStudent_IdAndInterviewer_IdOrderByCreatedAtDesc(studentId,interviewer.getId()).stream().map(this::feedbackMap).toList());
        result.put("limitations",List.of("Student claims and submitted artifacts are not independent proof until reviewed.","Review outcomes apply only to the recorded artifact and supported scope.","Missing evidence does not prove a skill is absent."));
        return result;
    }

    @Transactional(readOnly=true)
    public List<Map<String,Object>> questions(String email,Long studentId){
        User interviewer=access.requireActor(email,"TECH_INTERVIEWER");
        access.requireReviewerAssignment(interviewer,studentId);
        CareerProfile profile=profileRepository.findByUserIdWithSelectedRole(studentId).orElse(null);
        String role=profile==null?"the target role":(profile.getSelectedRole()!=null?profile.getSelectedRole().getTitle():profile.getDesiredRole());
        List<SkillClaim> claims=claimRepository.findAllByUser_IdOrderByCreatedAtDescIdDesc(studentId);
        Set<Long> superseded=claims.stream().filter(c->c.getSupersedesClaim()!=null).map(c->c.getSupersedesClaim().getId()).collect(java.util.stream.Collectors.toSet());
        LinkedHashSet<String> skills=new LinkedHashSet<>();
        for(SkillClaim c:claims) if(!superseded.contains(c.getId())) skills.add(c.getSkill().getCanonicalName());
        List<StudentProject> projects=studentProjectRepository.findAllByUserIdOrderByCreatedAtDesc(studentId);
        List<Map<String,Object>> pool=new ArrayList<>();
        for(String skill:skills){
            addQuestion(pool,"FOUNDATION",skill,"Explain the core principles of "+skill+" and how you would decide when to use it.");
            addQuestion(pool,"APPLICATION",skill,"Describe a real task where you used "+skill+". What inputs, steps and outputs were involved?");
            addQuestion(pool,"DESIGN",skill,"Design a maintainable solution using "+skill+" for a realistic production requirement.");
            addQuestion(pool,"DEBUGGING",skill,"A feature using "+skill+" suddenly fails. Explain your debugging sequence and how you verify the fix.");
            addQuestion(pool,"TRADE_OFFS",skill,"Compare two approaches available when working with "+skill+" and justify your choice.");
            addQuestion(pool,"SECURITY",skill,"What security or reliability risks should be considered when using "+skill+"?");
            addQuestion(pool,"TESTING",skill,"How would you test a component implemented with "+skill+"? Give concrete test cases.");
            addQuestion(pool,"DEPTH",skill,"What is a common misconception about "+skill+" and how would you explain the correct behaviour?");
        }
        for(StudentProject project:projects){
            String title=project.getTitle();
            addQuestion(pool,"PROJECT_OWNERSHIP",title,"Walk through the architecture of "+title+" and identify the parts you personally implemented.");
            addQuestion(pool,"PROJECT_DECISIONS",title,"For "+title+", describe one important technical decision, alternatives considered and why your choice was appropriate.");
            addQuestion(pool,"PROJECT_VALIDATION",title,"How did you test "+title+"? Describe a defect you found and how you confirmed the correction.");
            addQuestion(pool,"PROJECT_EVIDENCE",title,"What repository files, commits, tests or demonstrations best substantiate your contribution to "+title+"?");
            addQuestion(pool,"PROJECT_IMPROVEMENT",title,"If you had another development cycle for "+title+", what would you improve first and how would you measure the result?");
        }
        addQuestion(pool,"ROLE_FUNDAMENTALS",role,"What technical foundations are most important for a "+role+" and how would you demonstrate them?");
        addQuestion(pool,"ROLE_SCENARIO",role,"A production issue affects a system owned by a "+role+". How would you triage, communicate and resolve it?");
        addQuestion(pool,"ROLE_COLLABORATION",role,"How would you explain a complex technical trade-off to a teammate or stakeholder in a "+role+" position?");
        addQuestion(pool,"ROLE_QUALITY",role,"What would a high-quality deliverable look like for a "+role+" and how would you validate it?");
        addQuestion(pool,"ROLE_LEARNING",role,"Describe how you would approach an unfamiliar technology required for a "+role+" assignment.");

        // Build a large role/profile-specific bank, then shuffle so repeated generation is not identical.
        List<Map<String,Object>> expanded=new ArrayList<>(pool);
        List<String> focus=skills.isEmpty()?List.of(role):new ArrayList<>(skills);
        int variant=1;
        while(expanded.size()<70){
            String topic=focus.get((variant-1)%focus.size());
            String[] prompts={
                    "Explain a difficult concept in "+topic+" using a small example you could implement.",
                    "What assumptions can cause a solution involving "+topic+" to fail, and how would you detect them?",
                    "Describe how you would review another developer's implementation of "+topic+".",
                    "How would you measure correctness and performance for a "+topic+"-based solution?",
                    "What would you document so another engineer can maintain your "+topic+" implementation?",
                    "Describe a failure scenario involving "+topic+" and propose prevention and recovery steps.",
                    "How would you adapt a "+topic+" solution when requirements change midway?",
                    "What evidence would convince you that a "+topic+" implementation is production-ready?"
            };
            String[] scenarios={"a small team with a tight deadline","a high-traffic production system","a legacy application migration","a security-sensitive workflow","an unexpected production outage","a strict testing and release process","limited compute and storage resources","a changing customer requirement","an integration with an external service","a code review with conflicting opinions","a data consistency problem","a performance regression","a deployment rollback","a privacy-sensitive dataset","an accessibility requirement"};
            String prompt=prompts[(variant-1)%prompts.length]+" Apply your answer to this scenario: "+scenarios[(variant-1)%scenarios.length]+".";
            addQuestion(expanded,"PROFILE_SCENARIO",topic,prompt);
            variant++;
        }
        Collections.shuffle(expanded, ThreadLocalRandom.current());
        List<Map<String,Object>> result=new ArrayList<>();
        Set<String> seen=new HashSet<>();
        for(Map<String,Object> q:expanded){
            String text=String.valueOf(q.get("question"));
            if(seen.add(text)){
                q.put("id",UUID.randomUUID().toString());
                result.add(q);
            }
            if(result.size()>=50) break;
        }
        return result;
    }

    @Transactional
    public Map<String,Object> saveFeedback(String email,Long studentId,SubmitInterviewFeedbackRequest request){
        User interviewer=access.requireActor(email,"TECH_INTERVIEWER"); access.requireReviewerAssignment(interviewer,studentId); User student=access.requireStudent(studentId);
        CareerProfile profile=profileRepository.findByUserIdWithSelectedRole(studentId).orElse(null);
        String role=profile==null?null:(profile.getSelectedRole()!=null?profile.getSelectedRole().getTitle():profile.getDesiredRole());
        List<Long> artifactIds=request.getEvidenceArtifactIds()==null?List.of():request.getEvidenceArtifactIds().stream().distinct().toList();
        for(Long artifactId:artifactIds){EvidenceArtifact artifact=artifactRepository.findById(artifactId).orElseThrow(()->new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_REQUEST,"Selected evidence artifact was not found"));if(!artifact.getClaim().getUser().getId().equals(studentId))throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN,"Feedback can reference only this student's career-profile artifacts");}
        InterviewFeedback saved=feedbackRepository.save(InterviewFeedback.builder().student(student).interviewer(interviewer).targetRole(role).overallRating(request.getOverallRating()).technicalStrengths(request.getTechnicalStrengths().trim()).improvementAreas(request.getImprovementAreas().trim()).recommendation(request.getRecommendation()).limitations(request.getLimitations().trim()).evidenceArtifactIds(artifactIds.toString()).questionFeedbackJson(writeQuestionFeedback(request.getQuestionFeedback())).build());
        return feedbackMap(saved);
    }
    private static void addQuestion(List<Map<String,Object>> out,String type,String topic,String question){Map<String,Object> m=new LinkedHashMap<>();m.put("type",type);m.put("topic",topic);m.put("question",question);m.put("source","Generated from this candidate's current role, claims and project profile; interviewer should validate relevance.");out.add(m);}
    private static String writeQuestionFeedback(List<Map<String,String>> rows){
        try{return new ObjectMapper().writeValueAsString(rows==null?List.of():rows);}catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Question feedback could not be stored");}
    }
    private Map<String,Object> feedbackMap(InterviewFeedback f){
        Map<String,Object> m=new LinkedHashMap<>();m.put("id",f.getId());m.put("studentId",f.getStudent().getId());m.put("interviewerId",f.getInterviewer().getId());m.put("targetRole",f.getTargetRole());m.put("overallRating",f.getOverallRating());m.put("technicalStrengths",f.getTechnicalStrengths());m.put("improvementAreas",f.getImprovementAreas());m.put("recommendation",f.getRecommendation());m.put("limitations",f.getLimitations());m.put("evidenceArtifactIds",f.getEvidenceArtifactIds());m.put("questionFeedback",readQuestionFeedback(f.getQuestionFeedbackJson()));m.put("createdAt",f.getCreatedAt());return m;
    }
    private static List<Map<String,String>> readQuestionFeedback(String json){
        if(json==null||json.isBlank())return List.of();
        try{return new ObjectMapper().readValue(json,new TypeReference<List<Map<String,String>>>(){});}catch(Exception ex){return List.of();}
    }
}
