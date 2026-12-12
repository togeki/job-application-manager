package com.togeki.jobmanager.todo;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TodoRepository
        extends JpaRepository<Todo, Long> {

    // Find tasks belonging to a verified application
    @EntityGraph(attributePaths = "selectionStage")
    List<Todo> findByApplication_IdOrderByIdDesc(
            Long applicationId);

    // Find a task belonging to a verified application
    @EntityGraph(attributePaths = "selectionStage")
    Optional<Todo> findByIdAndApplication_Id(
            Long id,
            Long applicationId);

    // Find all tasks owned by the current user
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Todo> findByApplication_UserIdOrderByIdDesc(
            Long userId);

    // Find deadlines owned by the current user
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Todo>
        findByApplication_UserIdAndDueAtGreaterThanEqualAndDueAtLessThanOrderByDueAtAscIdAsc(
                Long userId,
                LocalDateTime start,
                LocalDateTime end);

    // Find tasks for multiple owned applications
    @EntityGraph(attributePaths = "application")
    List<Todo>
        findByApplication_UserIdAndApplication_IdInOrderByIdDesc(
                Long userId,
                List<Long> applicationIds);
}
