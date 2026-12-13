package com.togeki.jobmanager.experience;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.selection.SelectionStage;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "experiences")
public class SelectionExperience {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Required application association
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "application_id",
            nullable = false,
            updatable = false)
    private Application application;

    // Optional selection stage association
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selection_stage_id")
    private SelectionStage selectionStage;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(
            name = "experience_type",
            nullable = false,
            length = 30)
    private String experienceType = "OTHER";

    @Column(name = "experienced_at")
    private LocalDate experiencedAt;

    @Column(name = "format", length = 30)
    private String format;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    // Free-form experience notes
    @Column(columnDefinition = "TEXT")
    private String content;

    // Private reflection and improvement points
    @Column(columnDefinition = "TEXT")
    private String reflection;

    @CreationTimestamp
    @Column(
            name = "created_at",
            nullable = false,
            updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(
            name = "updated_at",
            nullable = false)
    private LocalDateTime updatedAt;

    public SelectionExperience() {
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public void setApplication(Application application) {
        this.application = application;
    }

    public SelectionStage getSelectionStage() {
        return selectionStage;
    }

    public void setSelectionStage(
            SelectionStage selectionStage) {

        this.selectionStage = selectionStage;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExperienceType() {
        return experienceType;
    }

    public void setExperienceType(String experienceType) {
        this.experienceType = experienceType;
    }

    public LocalDate getExperiencedAt() {
        return experiencedAt;
    }

    public void setExperiencedAt(LocalDate experiencedAt) {
        this.experiencedAt = experiencedAt;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(Integer durationMinutes) {
        this.durationMinutes = durationMinutes;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getReflection() {
        return reflection;
    }

    public void setReflection(String reflection) {
        this.reflection = reflection;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
    
    // Mark the experience as updated when questions change
    public void markUpdated() {
        this.updatedAt = LocalDateTime.now();
    }
}
