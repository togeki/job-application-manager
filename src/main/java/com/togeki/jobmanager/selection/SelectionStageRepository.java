package com.togeki.jobmanager.selection;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import org.springframework.data.jpa.repository.EntityGraph;

public interface SelectionStageRepository
        extends JpaRepository<SelectionStage, Long> {

    // 1. Find stages by application, ordered by sort_order
    List<SelectionStage>
        findByApplication_IdOrderBySortOrderAscIdAsc(
                Long applicationId);

    // 2. Find a specific stage belonging to an application
    Optional<SelectionStage>
        findByIdAndApplication_Id(
                Long id,
                Long applicationId);

    // 3. Check whether a sort order is already used
    boolean existsByApplication_IdAndSortOrder(
            Long applicationId,
            Integer sortOrder);

    // 4. Check duplicate sort order when updating
    boolean existsByApplication_IdAndSortOrderAndIdNot(
            Long applicationId,
            Integer sortOrder,
            Long id);

    // Find stages for multiple applications
    @EntityGraph(attributePaths = "application")
    List<SelectionStage>
        findByApplication_IdInOrderBySortOrderAscIdAsc(
                List<Long> applicationIds);
}
