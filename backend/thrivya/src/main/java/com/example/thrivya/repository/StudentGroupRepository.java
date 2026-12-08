package com.example.thrivya.repository;

import com.example.thrivya.model.StudentGroup;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface StudentGroupRepository extends JpaRepository<StudentGroup, Long> {
    List<StudentGroup> findAllByCreatedBy_OrganizationNameIgnoreCaseOrderByCreatedAtDesc(String organizationName);
    Optional<StudentGroup> findByIdAndCreatedBy_OrganizationNameIgnoreCase(Long id, String organizationName);
    Optional<StudentGroup> findByJoinToken(String joinToken);
}
