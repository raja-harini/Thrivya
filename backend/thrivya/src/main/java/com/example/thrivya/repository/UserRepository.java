package com.example.thrivya.repository;

import com.example.thrivya.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.List;
import com.example.thrivya.model.AccountRole;

public interface UserRepository extends JpaRepository<User,Long> {
    Optional<User> findByEmail(String email);
    boolean existsByEmail(String email);

    List<User> findAllByAccountRoleAndOrganizationNameIgnoreCaseOrderByUserNameAsc(
            AccountRole accountRole, String organizationName);
}
