package com.togeki.jobmanager.attachment;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttachmentRepository
        extends JpaRepository<Attachment, Long> {

    // Load files belonging to an owned application
    List<Attachment>
        findByApplication_UserIdAndApplication_IdOrderByUploadedAtDescIdDesc(
            Long userId,
            Long applicationId);

    // Find an attachment within its owned application
    Optional<Attachment>
        findByIdAndApplication_UserIdAndApplication_Id(
            Long id,
            Long userId,
            Long applicationId);

    // Lock an owned attachment before deleting or modifying it
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT a
            FROM Attachment a
            WHERE a.id = :attachmentId
              AND a.application.id = :applicationId
              AND a.application.userId = :userId
            """)
    Optional<Attachment> findOwnedForUpdate(
            @Param("attachmentId") Long attachmentId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);

    // Calculate the total file usage across all owned applications
    @Query("""
            SELECT COALESCE(SUM(a.sizeBytes), 0)
            FROM Attachment a
            WHERE a.application.userId = :userId
            """)
    long sumSizeBytesByUserId(
            @Param("userId") Long userId);
}
