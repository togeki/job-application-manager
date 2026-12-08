
package com.togeki.jobmanager.todo;

import java.time.LocalDateTime;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.selection.SelectionStage;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "todos")
public class Todo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Required application association
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    // Optional selection stage association
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selection_stage_id")
    private SelectionStage selectionStage;

    @Column(name = "title", nullable = false, length = 200)
    private String title;

    @Column(name = "description", columnDefinition = "TEXT")
    private String description;

    @Column(name = "due_at")
    private LocalDateTime dueAt;

    @Column(name = "is_due_date_only", nullable = false)
    private byte dueDateOnlyValue = 0;

    @Column(name = "is_completed", nullable = false)
    private byte completedValue = 0;

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    @CreationTimestamp
    @Column(name = "created_at",
            nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Todo() {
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

    public void setSelectionStage(SelectionStage selectionStage) {
        this.selectionStage = selectionStage;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public LocalDateTime getDueAt() {
        return dueAt;
    }

    public void setDueAt(LocalDateTime dueAt) {
        this.dueAt = dueAt;
    }

    public boolean isDueDateOnly() {
        return dueDateOnlyValue == 1;
    }

    public void setDueDateOnly(boolean dueDateOnly) {
        this.dueDateOnlyValue =
                (byte) (dueDateOnly ? 1 : 0);
    }

    public boolean isCompleted() {
        return completedValue == 1;
    }

    public void setCompleted(boolean completed) {
        this.completedValue =
                (byte) (completed ? 1 : 0);
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
