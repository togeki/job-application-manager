package com.togeki.jobmanager.application;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApplicationRepository
        extends JpaRepository<Application, Long> {

    // List applications owned by a user
    @EntityGraph(attributePaths = "company")
    List<Application> findByUserIdOrderByIdDesc(
            Long userId);

    // Find applications for an owned company
    @EntityGraph(attributePaths = "company")
    List<Application>
        findByUserIdAndCompany_IdOrderByIdDesc(
                Long userId,
                Long companyId);

    // Filter applications owned by a user by status
    @EntityGraph(attributePaths = "company")
    List<Application>
        findByUserIdAndStatusOrderByIdDesc(
                Long userId,
                String status);

    // Find an application within the owner's workspace
    @EntityGraph(attributePaths = "company")
    Optional<Application> findByIdAndUserId(
            Long id,
            Long userId);
}
