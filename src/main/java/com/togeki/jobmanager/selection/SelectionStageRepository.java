package com.togeki.jobmanager.selection;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;

public interface SelectionStageRepository
        extends JpaRepository<SelectionStage, Long> {

    // Find stages belonging to a verified application
    List<SelectionStage>
        findByApplication_IdOrderBySortOrderAscIdAsc(
                Long applicationId);

    // Find a stage belonging to a verified application
    Optional<SelectionStage>
        findByIdAndApplication_Id(
                Long id,
                Long applicationId);

    // Check whether a sort order is already used
    boolean existsByApplication_IdAndSortOrder(
            Long applicationId,
            Integer sortOrder);

    // Check duplicate sort order when updating
    boolean existsByApplication_IdAndSortOrderAndIdNot(
            Long applicationId,
            Integer sortOrder,
            Long id);

    // Find stages for multiple owned applications
    @EntityGraph(attributePaths = "application")
    List<SelectionStage>
        findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                Long userId,
                List<Long> applicationIds);
}
