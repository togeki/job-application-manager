package com.togeki.jobmanager.experience;

import java.util.List;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperiencePostQuestionRepository
        extends JpaRepository<ExperiencePostQuestion, Long> {

    // Find published questions for an owned experience
    @Query("""
            SELECT q
            FROM ExperiencePostQuestion q
            WHERE q.post.experience.id = :experienceId
              AND q.post.experience.application.id = :applicationId
              AND q.post.experience.application.userId = :userId
            ORDER BY q.sortOrder ASC, q.id ASC
            """)
    List<ExperiencePostQuestion> findOwnedQuestions(
            @Param("experienceId") Long experienceId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);

    // Lock published questions before replacement or deletion
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT q
            FROM ExperiencePostQuestion q
            WHERE q.post.experience.id = :experienceId
              AND q.post.experience.application.id = :applicationId
              AND q.post.experience.application.userId = :userId
            ORDER BY q.sortOrder ASC, q.id ASC
            """)
    List<ExperiencePostQuestion> findOwnedQuestionsForUpdate(
            @Param("experienceId") Long experienceId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);

    // Load questions for a bounded batch of published posts
    @Query("""
            SELECT q
            FROM ExperiencePostQuestion q
            WHERE q.post.id IN :postIds
            ORDER BY q.post.id ASC,
                     q.sortOrder ASC,
                     q.id ASC
            """)
    List<ExperiencePostQuestion> findCommunityQuestions(
            @Param("postIds") List<Long> postIds);

}
