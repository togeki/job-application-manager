package com.togeki.jobmanager.application;

import java.net.URI;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;

import com.togeki.jobmanager.company.Company;
import com.togeki.jobmanager.company.CompanyRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.togeki.jobmanager.user.CurrentUserService;

@Service
public class ApplicationService {

    private static final Set<String> VALID_STATUSES = Set.of(
            "CONSIDERING",
            "APPLIED",
            "SCREENING",
            "OFFER",
            "REJECTED",
            "WITHDRAWN"
    );

    private final ApplicationRepository applicationRepository;
    private final CompanyRepository companyRepository;
    private final CurrentUserService currentUserService;

    // Constructor injection
    public ApplicationService(
            ApplicationRepository applicationRepository,
            CompanyRepository companyRepository,
            CurrentUserService currentUserService) {

        this.applicationRepository = applicationRepository;
        this.companyRepository = companyRepository;
        this.currentUserService = currentUserService;
    }

    // 1. Get application records owned by the current user
    @Transactional(readOnly = true)
    public List<Application> findAll() {

        return applicationRepository
                .findByUserIdOrderByIdDesc(
                    currentUserService.requireUserId());
    }

    // 2. Filter by company within the current user's workspace
    @Transactional(readOnly = true)
    public List<Application> findByCompanyId(Long companyId) {

        return applicationRepository
                .findByUserIdAndCompany_IdOrderByIdDesc(
                    currentUserService.requireUserId(),
                    companyId);
    }

    // 3. Filter by status within the current user's workspace
    @Transactional(readOnly = true)
    public List<Application> findByStatus(String status) {

        return applicationRepository
                .findByUserIdAndStatusOrderByIdDesc(
                    currentUserService.requireUserId(),
                    normalizeStatus(status));
    }

    // 4. Find an application owned by the current user
    @Transactional(readOnly = true)
    public Application findById(Long id) {

        return applicationRepository
                .findByIdAndUserId(
                    id,
                    currentUserService.requireUserId())
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Application not found: " + id));
    }

    // 5. Create an application
    @Transactional
    public Application create(
            Long companyId,
            String positionName,
            Short recruitmentYear,
            String jobPostingUrl,
            String status,
            LocalDate appliedAt) {

        Company company = findCompany(companyId);

        Application application = new Application(
                currentUserService.requireUserId());

        applyFields(
                application,
                company,
                positionName,
                recruitmentYear,
                jobPostingUrl,
                status,
                appliedAt
        );

        return applicationRepository.save(application);
    }

    // 6. Update an application
    @Transactional
    public Application update(
            Long id,
            Long companyId,
            String positionName,
            Short recruitmentYear,
            String jobPostingUrl,
            String status,
            LocalDate appliedAt) {

        Application application = findById(id);
        Company company = findCompany(companyId);

        applyFields(
                application,
                company,
                positionName,
                recruitmentYear,
                jobPostingUrl,
                status,
                appliedAt
        );

        return applicationRepository.save(application);
    }

    // 7. Delete an application
    @Transactional
    public void delete(Long id) {

        Application application = findById(id);

        try {
            applicationRepository.delete(application);
            applicationRepository.flush();

        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException(
                    "This application has related records " +
                    "and cannot be deleted.", ex);
        }
    }

    // Find a company owned by the current user
    private Company findCompany(Long companyId) {

        if (companyId == null) {

            throw new IllegalArgumentException(
                    "Company is required.");
        }

        Long userId =
                currentUserService.requireUserId();

        return companyRepository
                .findByIdAndUserId(companyId, userId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Company not found: " + companyId));
    }

    // Validate and set application fields
    private void applyFields(
            Application application,
            Company company,
            String positionName,
            Short recruitmentYear,
            String jobPostingUrl,
            String status,
            LocalDate appliedAt) {

        if (positionName == null ||
                positionName.isBlank()) {
            throw new IllegalArgumentException(
                    "Position name is required.");
        }

        String normalizedPosition = positionName.trim();

        if (normalizedPosition.length() > 150) {
            throw new IllegalArgumentException(
                    "Position name is too long.");
        }

        if (recruitmentYear != null &&
                (recruitmentYear < 2000 ||
                 recruitmentYear > 2100)) {
            throw new IllegalArgumentException(
                    "Invalid recruitment year.");
        }

        String normalizedUrl = blankToNull(jobPostingUrl);

        if (normalizedUrl != null) {
            if (normalizedUrl.length() > 2048) {
                throw new IllegalArgumentException(
                        "Job posting URL is too long.");
            }

            try {
                URI uri = URI.create(normalizedUrl);
                String scheme = uri.getScheme();

                if (scheme == null ||
                        (!scheme.equalsIgnoreCase("http") &&
                         !scheme.equalsIgnoreCase("https")) ||
                        uri.getHost() == null) {

                    throw new IllegalArgumentException(
                            "Invalid job posting URL.");
                }

            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(
                        "Invalid job posting URL.", ex);
            }
        }

        application.setCompany(company);
        application.setPositionName(normalizedPosition);
        application.setRecruitmentYear(recruitmentYear);
        application.setJobPostingUrl(normalizedUrl);
        application.setStatus(normalizeStatus(status));
        application.setAppliedAt(appliedAt);
    }

    private String normalizeStatus(String status) {

        String normalized =
                status == null || status.isBlank()
                        ? "CONSIDERING"
                        : status.trim().toUpperCase(Locale.ROOT);

        if (!VALID_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid application status: " + normalized);
        }

        return normalized;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank()
                ? null
                : value.trim();
    }
}
