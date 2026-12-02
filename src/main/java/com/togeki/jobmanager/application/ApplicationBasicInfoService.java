
package com.togeki.jobmanager.application;

import com.togeki.jobmanager.company.CompanyService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ApplicationBasicInfoService {

    private final ApplicationService applicationService;
    private final CompanyService companyService;

    public ApplicationBasicInfoService(
            ApplicationService applicationService,
            CompanyService companyService) {

        this.applicationService = applicationService;
        this.companyService = companyService;
    }

    // Update company and application in a single transaction
    @Transactional
    public void update(
            Long applicationId,
            ApplicationBasicInfoForm form) {

        Application jobApplication =
                applicationService.findById(applicationId);

        Long companyId =
                jobApplication.getCompany().getId();

        // Update the existing company
        companyService.update(
                companyId,
                form.getCompanyName(),
                form.getIndustry(),
                form.getWebsiteUrl());

        // Update the existing application
        applicationService.update(
                applicationId,
                companyId,
                form.getPositionName(),
                form.getRecruitmentYear(),
                form.getJobPostingUrl(),
                form.getStatus(),
                form.getAppliedAt());
    }
}
