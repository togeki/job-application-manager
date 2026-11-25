
package com.togeki.jobmanager.schedule;

import java.time.LocalDateTime;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.selection.SelectionStage;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "schedules")
public class Schedule {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Each schedule belongs to an application
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    // Optional link to a selection stage
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selection_stage_id")
    private SelectionStage selectionStage;

    // Event title
    @Column(name = "title", nullable = false, length = 200)
    private String title;

    // Event type: INTERVIEW, EXAM, etc.
    @Column(name = "event_type", nullable = false, length = 30)
    private String eventType;

    // Scheduled start date and time
    @Column(name = "start_at", nullable = false)
    private LocalDateTime startAt;

    // Optional end date and time
    @Column(name = "end_at")
    private LocalDateTime endAt;

    // Stored as 0 or 1 in MySQL TINYINT
    @Column(name = "is_date_only", nullable = false)
    private byte dateOnlyValue = 0;

    // Online meeting URL
    @Column(name = "meeting_url", length = 2048)
    private String meetingUrl;

    // Physical meeting location
    @Column(name = "location", length = 255)
    private String location;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public Schedule() {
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

    public String getEventType() {
        return eventType;
    }

    public void setEventType(String eventType) {
        this.eventType = eventType;
    }

    public LocalDateTime getStartAt() {
        return startAt;
    }

    public void setStartAt(LocalDateTime startAt) {
        this.startAt = startAt;
    }

    public LocalDateTime getEndAt() {
        return endAt;
    }

    public void setEndAt(LocalDateTime endAt) {
        this.endAt = endAt;
    }

    public boolean isDateOnly() {
        return dateOnlyValue == 1;
    }

    public void setDateOnly(boolean dateOnly) {
        this.dateOnlyValue = (byte) (dateOnly ? 1 : 0);
    }

    public String getMeetingUrl() {
        return meetingUrl;
    }

    public void setMeetingUrl(String meetingUrl) {
        this.meetingUrl = meetingUrl;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
