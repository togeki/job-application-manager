
package com.togeki.jobmanager.company;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CompanyRepository
        extends JpaRepository<Company, Long> {

    // Search companies by name
    List<Company> findByNameContainingIgnoreCase(String name);

    // Count applications belonging to a company
    @Query(value = """
            SELECT COUNT(*)
            FROM applications
            WHERE company_id = :companyId
            """, nativeQuery = true)
    long countApplicationsByCompanyId(
            @Param("companyId") Long companyId);
}
