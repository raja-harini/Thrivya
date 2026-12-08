package com.example.thrivya.repository;

import com.example.thrivya.model.StudentGroupMember;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface StudentGroupMemberRepository extends JpaRepository<StudentGroupMember, Long> {
    List<StudentGroupMember> findAllByGroup_IdOrderByAddedAtDesc(Long groupId);
    boolean existsByGroup_IdAndStudent_Id(Long groupId, Long studentId);
    void deleteByGroup_IdAndStudent_Id(Long groupId, Long studentId);
    long countByGroup_Id(Long groupId);
}
