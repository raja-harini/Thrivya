package com.example.thrivya.repository;
import com.example.thrivya.model.InterviewerProfile;import org.springframework.data.jpa.repository.JpaRepository;import java.util.*;
public interface InterviewerProfileRepository extends JpaRepository<InterviewerProfile,Long>{
    List<InterviewerProfile> findAllByOrganizationNameIgnoreCaseOrderByUser_UserNameAsc(String organizationName);
    Optional<InterviewerProfile> findByUser_Id(Long userId);
}
