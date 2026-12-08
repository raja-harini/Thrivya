package com.example.thrivya.repository;

import com.example.thrivya.model.StudentProfile;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StudentProfileRepository extends JpaRepository<StudentProfile, Long> {
    Optional<StudentProfile> findByUser_Id(Long userId);
    List<StudentProfile> findAllByUser_OrganizationNameIgnoreCaseOrderByUser_UserNameAsc(String organizationName);
}
