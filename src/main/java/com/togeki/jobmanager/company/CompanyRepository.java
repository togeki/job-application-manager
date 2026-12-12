package com.togeki.jobmanager.company;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository
        extends JpaRepository<Company, Long> {

    // List companies owned by a user
    List<Company> findByUserIdOrderByNameAsc(
            Long userId);

    // Search companies owned by a user
    List<Company>
        findByUserIdAndNameContainingIgnoreCaseOrderByNameAsc(
                Long userId,
                String name);

    // Find a company within the owner's workspace
    Optional<Company> findByIdAndUserId(
            Long id,
            Long userId);

    // Count applications belonging to a verified company
    @Query(value = """
            SELECT COUNT(*)
            FROM applications
            WHERE company_id = :companyId
            """, nativeQuery = true)
    long countApplicationsByCompanyId(
            @Param("companyId") Long companyId);
}
