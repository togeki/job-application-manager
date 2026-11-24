
package com.togeki.jobmanager.application;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface ApplicationRepository
        extends JpaRepository<Application, Long> {

    // List all applications, newest first
    @EntityGraph(attributePaths = "company")
    List<Application> findAllByOrderByIdDesc();

    // Find applications belonging to a company
    @EntityGraph(attributePaths = "company")
    List<Application> findByCompany_IdOrderByIdDesc(Long companyId);

    // Find applications by status
    @EntityGraph(attributePaths = "company")
    List<Application> findByStatusOrderByIdDesc(String status);

    @EntityGraph(attributePaths = "company")
    Optional<Application> findById(Long id);
}
