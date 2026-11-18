
package com.togeki.jobmanager.company;

import java.net.URI;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CompanyService {

    private final CompanyRepository companyRepository;

    // Constructor injection
    public CompanyService(CompanyRepository companyRepository) {
        this.companyRepository = companyRepository;
    }

    // 1. List and search companies
    @Transactional(readOnly = true)
    public List<Company> findAll(String keyword) {

        if (keyword == null || keyword.isBlank()) {
            return companyRepository.findAll(
                    Sort.by(Sort.Direction.ASC, "name"));
        }

        return companyRepository
                .findByNameContainingIgnoreCase(keyword.trim());
    }

    // 2. Find one company by ID
    @Transactional(readOnly = true)
    public Company findById(Long id) {

        return companyRepository.findById(id)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Company not found: " + id));
    }

    // 3. Create a company
    @Transactional
    public Company create(
            String name,
            String industry,
            String websiteUrl) {

        Company company = new Company();

        applyFields(company, name, industry, websiteUrl);

        return companyRepository.save(company);
    }

    // 4. Update a company
    @Transactional
    public Company update(
            Long id,
            String name,
            String industry,
            String websiteUrl) {

        Company company = findById(id);

        applyFields(company, name, industry, websiteUrl);

        return companyRepository.save(company);
    }

    // 5. Delete a company
    @Transactional
    public void delete(Long id) {

        Company company = findById(id);

        long applicationCount =
                companyRepository.countApplicationsByCompanyId(id);

        if (applicationCount > 0) {
            throw new IllegalStateException(
                    "This company has application records " +
                    "and cannot be deleted.");
        }

        try {
            companyRepository.delete(company);
            companyRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException(
                    "This company is still referenced " +
                    "by other records.", ex);
        }
    }

    // Validate and apply company fields
    private void applyFields(
            Company company,
            String name,
            String industry,
            String websiteUrl) {

        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException(
                    "Company name is required.");
        }

        String normalizedName = name.trim();
        String normalizedIndustry = blankToNull(industry);
        String normalizedUrl = blankToNull(websiteUrl);

        if (normalizedName.length() > 200) {
            throw new IllegalArgumentException(
                    "Company name is too long.");
        }

        if (normalizedIndustry != null &&
                normalizedIndustry.length() > 100) {
            throw new IllegalArgumentException(
                    "Industry is too long.");
        }

        if (normalizedUrl != null) {
            if (normalizedUrl.length() > 2048) {
                throw new IllegalArgumentException(
                        "Website URL is too long.");
            }

            try {
                URI uri = URI.create(normalizedUrl);
                String scheme = uri.getScheme();

                if (scheme == null ||
                        (!scheme.equalsIgnoreCase("http") &&
                         !scheme.equalsIgnoreCase("https")) ||
                        uri.getHost() == null) {
                    throw new IllegalArgumentException(
                            "Invalid website URL.");
                }
            } catch (IllegalArgumentException ex) {
                throw new IllegalArgumentException(
                        "Invalid website URL.", ex);
            }
        }

        company.setName(normalizedName);
        company.setIndustry(normalizedIndustry);
        company.setWebsiteUrl(normalizedUrl);
    }

    private String blankToNull(String value) {

        if (value == null || value.isBlank()) {
            return null;
        }

        return value.trim();
    }
}
