package com.togeki.jobmanager.todo;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;

public interface TodoRepository
        extends JpaRepository<Todo, Long> {

    // Find tasks belonging to an application
    @EntityGraph(attributePaths = "selectionStage")
    List<Todo> findByApplication_IdOrderByIdDesc(
            Long applicationId);

    // Find a task belonging to a specific application
    @EntityGraph(attributePaths = "selectionStage")
    Optional<Todo> findByIdAndApplication_Id(
            Long id,
            Long applicationId);

    // Find all tasks with their related application information
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Todo> findAllByOrderByIdDesc();

    // Find task deadlines within a date range
    @EntityGraph(attributePaths = {
            "application",
            "application.company",
            "selectionStage"
    })
    List<Todo>
        findByDueAtGreaterThanEqualAndDueAtLessThanOrderByDueAtAscIdAsc(
                LocalDateTime start,
                LocalDateTime end);

    // Find tasks for multiple applications
    @EntityGraph(attributePaths = "application")
    List<Todo> findByApplication_IdInOrderByIdDesc(
            List<Long> applicationIds);
}
