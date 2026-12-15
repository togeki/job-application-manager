package com.togeki.jobmanager.note;

import java.util.List;
import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoteRepository
        extends JpaRepository<Note, Long> {

    // Load notes belonging to an owned application
    List<Note>
        findByApplication_UserIdAndApplication_IdOrderByUpdatedAtDescIdDesc(
            Long userId,
            Long applicationId);

    // Find a note within its owned application
    Optional<Note>
        findByIdAndApplication_UserIdAndApplication_Id(
            Long id,
            Long userId,
            Long applicationId);

    // Lock an owned note before updating or deleting it
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            SELECT n
            FROM Note n
            WHERE n.id = :noteId
              AND n.application.id = :applicationId
              AND n.application.userId = :userId
            """)
    Optional<Note> findOwnedForUpdate(
            @Param("noteId") Long noteId,
            @Param("applicationId") Long applicationId,
            @Param("userId") Long userId);
}
