
package com.togeki.jobmanager.application;

import com.togeki.jobmanager.company.Company;
import com.togeki.jobmanager.company.CompanyService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationRegistrationService {

    private final CompanyService companyService;
    private final ApplicationService applicationService;

    public ApplicationRegistrationService(
            CompanyService companyService,
            ApplicationService applicationService) {

        this.companyService = companyService;
        this.applicationService = applicationService;
    }

    // Register an application with a new or existing company
    @Transactional
    public Application register(
            ApplicationRegistrationForm form) {

        Company company;

        if (form.getCompanyId() != null) {

            // Reuse the existing company without modifying it
            company = companyService.findById(
                    form.getCompanyId());

        } else {

            // Create a new company
            company = companyService.create(
                    form.getCompanyName(),
                    form.getIndustry(),
                    form.getWebsiteUrl());
        }

        // Create the application linked to the company
        return applicationService.create(
                company.getId(),
                form.getPositionName(),
                form.getRecruitmentYear(),
                form.getJobPostingUrl(),
                form.getStatus(),
                form.getAppliedAt());
    }
}
