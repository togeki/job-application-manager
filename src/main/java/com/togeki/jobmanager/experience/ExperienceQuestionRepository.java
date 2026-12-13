package com.togeki.jobmanager.experience;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperienceQuestionRepository
        extends JpaRepository<ExperienceQuestion, Long> {

    // Find questions belonging to an owned experience
    List<ExperienceQuestion>
        findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdOrderBySortOrderAscIdAsc(
                Long userId,
                Long applicationId,
                Long experienceId);

    // Load questions for multiple owned experiences
    List<ExperienceQuestion>
        findByExperience_Application_UserIdAndExperience_Application_IdAndExperience_IdInOrderBySortOrderAscIdAsc(
                Long userId,
                Long applicationId,
                List<Long> experienceIds);

    // Lock the current question rows before replacing them
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT q
            FROM ExperienceQuestion q
            WHERE q.experience.application.userId = :userId
              AND q.experience.application.id = :applicationId
              AND q.experience.id = :experienceId
            ORDER BY q.sortOrder ASC, q.id ASC
            """)
    List<ExperienceQuestion> findQuestionsForUpdate(
            @Param("userId") Long userId,
            @Param("applicationId") Long applicationId,
            @Param("experienceId") Long experienceId);
}
