
package com.togeki.jobmanager.schedule;

import java.time.LocalDate;
import java.time.LocalTime;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class ScheduleForm {

    // Optional selection stage
    private Long selectionStageId;

    // Event title
    @NotBlank(message = "日程タイトルを入力してください。")
    @Size(max = 200, message = "タイトルは200文字以内で入力してください。")
    private String title;

    // Event type
    @NotBlank(message = "日程種別を選択してください。")
    @Pattern(
        regexp = "INTERVIEW|EXAM|BRIEFING|OTHER",
        message = "日程種別が正しくありません。"
    )
    private String eventType = "INTERVIEW";

    // Event date
    @NotNull(message = "実施日を入力してください。")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate eventDate;

    // Start time, optional only when dateOnly is true
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime;

    // Optional end time
    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime;

    // Date-only event
    private boolean dateOnly = false;

    // Online meeting URL
    @Size(max = 2048, message = "URLは2048文字以内で入力してください。")
    private String meetingUrl;

    // Physical meeting location
    @Size(max = 255, message = "場所は255文字以内で入力してください。")
    private String location;

    public ScheduleForm() {
    }

    // Cross-field validation
    @AssertTrue(message =
            "開始時刻と終了時刻を確認してください。")
    public boolean isTimeInputValid() {

        if (dateOnly) {
            return startTime == null && endTime == null;
        }

        if (startTime == null) {
            return false;
        }

        return endTime == null ||
                endTime.isAfter(startTime);
    }

    public Long getSelectionStageId() {
        return selectionStageId;
    }

    public void setSelectionStageId(Long selectionStageId) {
        this.selectionStageId = selectionStageId;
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

    public LocalDate getEventDate() {
        return eventDate;
    }

    public void setEventDate(LocalDate eventDate) {
        this.eventDate = eventDate;
    }

    public LocalTime getStartTime() {
        return startTime;
    }

    public void setStartTime(LocalTime startTime) {
        this.startTime = startTime;
    }

    public LocalTime getEndTime() {
        return endTime;
    }

    public void setEndTime(LocalTime endTime) {
        this.endTime = endTime;
    }

    public boolean isDateOnly() {
        return dateOnly;
    }

    public void setDateOnly(boolean dateOnly) {
        this.dateOnly = dateOnly;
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
}
