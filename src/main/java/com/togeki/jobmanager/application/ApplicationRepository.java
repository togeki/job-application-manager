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

    // List applications for a company owned by a user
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


    // Legacy queries retained until ownership migration is complete

    @EntityGraph(attributePaths = "company")
    List<Application> findAllByOrderByIdDesc();

    @EntityGraph(attributePaths = "company")
    List<Application> findByCompany_IdOrderByIdDesc(
            Long companyId);

    @EntityGraph(attributePaths = "company")
    List<Application> findByStatusOrderByIdDesc(
            String status);

    @EntityGraph(attributePaths = "company")
    Optional<Application> findById(Long id);
}
