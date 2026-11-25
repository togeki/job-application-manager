
package com.togeki.jobmanager.selection;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationRepository;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SelectionStageService {

    // Allowed selection stage statuses
    private static final Set<String> VALID_STATUSES = Set.of(
            "PENDING",
            "IN_PROGRESS",
            "WAITING_RESULT",
            "PASSED",
            "FAILED",
            "SKIPPED"
    );

    private final SelectionStageRepository stageRepository;
    private final ApplicationRepository applicationRepository;

    public SelectionStageService(
            SelectionStageRepository stageRepository,
            ApplicationRepository applicationRepository) {

        this.stageRepository = stageRepository;
        this.applicationRepository = applicationRepository;
    }

    // 1. List stages belonging to an application
    @Transactional(readOnly = true)
    public List<SelectionStage> findByApplicationId(
            Long applicationId) {

        findApplication(applicationId);

        return stageRepository
                .findByApplication_IdOrderBySortOrderAscIdAsc(
                        applicationId);
    }

    // 2. Find a specific stage
    @Transactional(readOnly = true)
    public SelectionStage findById(
            Long applicationId,
            Long stageId) {

        return stageRepository
                .findByIdAndApplication_Id(stageId, applicationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Selection stage not found: " + stageId));
    }

    // 3. Create a selection stage
    @Transactional
    public SelectionStage create(
            Long applicationId,
            String stageName,
            Integer sortOrder,
            String status,
            LocalDateTime resultAt,
            String remarks) {

        Application application = findApplication(applicationId);

        validateSortOrder(sortOrder);

        if (stageRepository.existsByApplication_IdAndSortOrder(
                applicationId, sortOrder)) {

            throw new IllegalArgumentException(
                    "Sort order is already used.");
        }

        SelectionStage stage = new SelectionStage();

        stage.setApplication(application);

        applyFields(
                stage,
                stageName,
                sortOrder,
                status,
                resultAt,
                remarks);

        return stageRepository.save(stage);
    }

    // 4. Update a selection stage
    @Transactional
    public SelectionStage update(
            Long applicationId,
            Long stageId,
            String stageName,
            Integer sortOrder,
            String status,
            LocalDateTime resultAt,
            String remarks) {

        SelectionStage stage =
                findById(applicationId, stageId);

        validateSortOrder(sortOrder);

        if (stageRepository
                .existsByApplication_IdAndSortOrderAndIdNot(
                        applicationId, sortOrder, stageId)) {

            throw new IllegalArgumentException(
                    "Sort order is already used.");
        }

        applyFields(
                stage,
                stageName,
                sortOrder,
                status,
                resultAt,
                remarks);

        return stageRepository.save(stage);
    }

    // 5. Delete a selection stage
    @Transactional
    public void delete(Long applicationId, Long stageId) {

        SelectionStage stage = findById(applicationId, stageId);

        try {
            stageRepository.delete(stage);
            stageRepository.flush();

        } catch (DataIntegrityViolationException ex) {
            throw new IllegalStateException(
                    "This selection stage cannot be deleted " +
                    "because related records exist.", ex);
        }
    }

    // Verify that the application exists
    private Application findApplication(Long applicationId) {

        if (applicationId == null) {
            throw new IllegalArgumentException(
                    "Application ID is required.");
        }

        return applicationRepository.findById(applicationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Application not found: " + applicationId));
    }

    // Validate and apply field values
    private void applyFields(
            SelectionStage stage,
            String stageName,
            Integer sortOrder,
            String status,
            LocalDateTime resultAt,
            String remarks) {

        if (stageName == null || stageName.isBlank()) {
            throw new IllegalArgumentException(
                    "Stage name is required.");
        }

        String normalizedName = stageName.trim();

        if (normalizedName.length() > 100) {
            throw new IllegalArgumentException(
                    "Stage name is too long.");
        }

        validateSortOrder(sortOrder);

        stage.setStageName(normalizedName);
        stage.setSortOrder(sortOrder);
        stage.setStatus(normalizeStatus(status));
        stage.setResultAt(resultAt);
        stage.setRemarks(blankToNull(remarks));
    }

    private void validateSortOrder(Integer sortOrder) {

        if (sortOrder == null || sortOrder < 1) {
            throw new IllegalArgumentException(
                    "Sort order must be a positive number.");
        }
    }

    private String normalizeStatus(String status) {

        String normalized =
                status == null || status.isBlank()
                        ? "PENDING"
                        : status.trim().toUpperCase(Locale.ROOT);

        if (!VALID_STATUSES.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid selection stage status: " + normalized);
        }

        return normalized;
    }

    private String blankToNull(String value) {

        return value == null || value.isBlank()
                ? null
                : value.trim();
    }
}
