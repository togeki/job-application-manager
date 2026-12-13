package com.togeki.jobmanager.experience;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperienceRepository
        extends JpaRepository<SelectionExperience, Long> {

    // List experiences belonging to an owned application
    @EntityGraph(attributePaths = "selectionStage")
    List<SelectionExperience>
        findByApplication_UserIdAndApplication_IdOrderByExperiencedAtDescCreatedAtDescIdDesc(
                Long userId,
                Long applicationId);

    // Find a private experience within the owner's application
    @EntityGraph(attributePaths = "selectionStage")
    Optional<SelectionExperience>
        findByIdAndApplication_UserIdAndApplication_Id(
                Long id,
                Long userId,
                Long applicationId);
                
    // Lock an owned experience before updating or deleting it
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT e
            FROM SelectionExperience e
            WHERE e.id = :experienceId
              AND e.application.id = :applicationId
              AND e.application.userId = :userId
            """)
    Optional<SelectionExperience> findOwnedForUpdate(
            @Param("experienceId") Long experienceId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);
}
