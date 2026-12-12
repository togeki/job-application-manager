package com.togeki.jobmanager.schedule;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ScheduleRepository
        extends JpaRepository<Schedule, Long> {

    // Find schedules belonging to a verified application
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Schedule>
        findByApplication_IdOrderByStartAtAscIdAsc(
                Long applicationId);

    // Find schedules within the current user's date range
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Schedule>
        findByApplication_UserIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtAscIdAsc(
                Long userId,
                LocalDateTime start,
                LocalDateTime end);

    // Find a schedule belonging to a verified application
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    Optional<Schedule> findByIdAndApplication_Id(
            Long id,
            Long applicationId);

    // Find schedules for multiple owned applications
    @EntityGraph(attributePaths = {
            "application",
            "selectionStage"
    })
    List<Schedule>
        findByApplication_UserIdAndApplication_IdInOrderByStartAtAscIdAsc(
                Long userId,
                List<Long> applicationIds);
}
