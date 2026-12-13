package com.togeki.jobmanager.experience;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ExperiencePostRepository
        extends JpaRepository<ExperiencePost, Long> {

    // Find a published snapshot owned by the current user
    @Query("""
            SELECT p
            FROM ExperiencePost p
            WHERE p.experience.id = :experienceId
              AND p.experience.application.id = :applicationId
              AND p.experience.application.userId = :userId
            """)
    Optional<ExperiencePost> findOwnedPost(
            @Param("experienceId") Long experienceId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);

    // Lock an owned snapshot before updating or withdrawing
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT p
            FROM ExperiencePost p
            WHERE p.experience.id = :experienceId
              AND p.experience.application.id = :applicationId
              AND p.experience.application.userId = :userId
            """)
    Optional<ExperiencePost> findOwnedPostForUpdate(
            @Param("experienceId") Long experienceId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);

    // Find published experience IDs for an owned application
    @Query("""
            SELECT p.experience.id
            FROM ExperiencePost p
            WHERE p.experience.application.id = :applicationId
              AND p.experience.application.userId = :userId
            """)
    List<Long> findPublishedExperienceIds(
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);
}
