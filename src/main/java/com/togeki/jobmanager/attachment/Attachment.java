package com.togeki.jobmanager.attachment;

import java.time.LocalDateTime;
import java.util.Objects;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.note.Note;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "attachments")
public class Attachment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Ownership is inherited from the application
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "application_id",
            nullable = false,
            updatable = false)
    private Application application;

    // Optional note association
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "note_id")
    private Note note;

    @Column(
            name = "original_filename",
            nullable = false,
            length = 255,
            updatable = false)
    private String originalFilename;

    @Column(
            name = "object_key",
            nullable = false,
            unique = true,
            length = 500,
            updatable = false)
    private String objectKey;

    @Column(
            name = "content_type",
            nullable = false,
            length = 100,
            updatable = false)
    private String contentType;

    @Column(
            name = "size_bytes",
            nullable = false,
            updatable = false)
    private Long sizeBytes;

    @CreationTimestamp
    @Column(
            name = "uploaded_at",
            nullable = false,
            updatable = false)
    private LocalDateTime uploadedAt;

    protected Attachment() {
    }

    public Attachment(
            Application application,
            String originalFilename,
            String objectKey,
            String contentType,
            long sizeBytes) {

        this.application =
                Objects.requireNonNull(application);

        this.originalFilename =
                Objects.requireNonNull(originalFilename);

        this.objectKey =
                Objects.requireNonNull(objectKey);

        this.contentType =
                Objects.requireNonNull(contentType);

        if (sizeBytes <= 0) {

            throw new IllegalArgumentException(
                    "Invalid attachment size.");
        }

        this.sizeBytes = sizeBytes;
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public Note getNote() {
        return note;
    }
    
    // Associate a note belonging to the same application
    void setNote(Note note) {

        if (note != null
                && !Objects.equals(
                    application.getId(),
                    note.getApplication().getId())) {

            throw new IllegalArgumentException(
                    "The note belongs to another application.");
        }

        this.note = note;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getContentType() {
        return contentType;
    }

    public Long getSizeBytes() {
        return sizeBytes;
    }

    public LocalDateTime getUploadedAt() {
        return uploadedAt;
    }
}
