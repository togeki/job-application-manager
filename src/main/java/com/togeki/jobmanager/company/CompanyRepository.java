
package com.togeki.jobmanager.company;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface CompanyRepository
        extends JpaRepository<Company, Long> {

    // Search companies by name, ignoring case
    List<Company> findByNameContainingIgnoreCase(String name);
}
