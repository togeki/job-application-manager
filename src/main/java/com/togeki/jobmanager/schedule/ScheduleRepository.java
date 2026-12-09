
package com.togeki.jobmanager.schedule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository
        extends JpaRepository<Schedule, Long> {

    // 1. Find schedules belonging to an application
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Schedule> findByApplication_IdOrderByStartAtAscIdAsc(
            Long applicationId);

    // 2. Find schedules linked to a selection stage
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Schedule> findBySelectionStage_IdOrderByStartAtAscIdAsc(
            Long selectionStageId);

    // 3. Find schedules within a date range
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Schedule>
        findByStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtAscIdAsc(
                LocalDateTime start,
                LocalDateTime end);

    // 4. Find a schedule belonging to a specific application
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    Optional<Schedule> findByIdAndApplication_Id(
            Long id,
            Long applicationId);

    // Find schedules for multiple applications
    @EntityGraph(attributePaths = {
            "application",
            "selectionStage"
    })
    List<Schedule>
        findByApplication_IdInOrderByStartAtAscIdAsc(
                List<Long> applicationIds);
}
