
package com.togeki.jobmanager.selection;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class SelectionPlanningForm {

    // Selection stage information

    @NotBlank(message = "選考ステップ名を入力してください。")
    @Size(max = 100, message = "ステップ名は100文字以内で入力してください。")
    private String stageName;

    @NotBlank(message = "選考状況を選択してください。")
    @Pattern(
        regexp = "PENDING|IN_PROGRESS|WAITING_RESULT|PASSED|FAILED|SKIPPED",
        message = "選考状況が正しくありません。"
    )
    private String status = "PENDING";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime resultAt;

    @Size(max = 10000, message = "備考は10000文字以内で入力してください。")
    private String remarks;

    // Optional schedule information

    @Pattern(
        regexp = "AUTO|INTERVIEW|EXAM|BRIEFING|OTHER",
        message = "日程種別が正しくありません。"
    )
    private String eventType = "AUTO";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate eventDate;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime;

    @Size(max = 2048, message = "URLは2048文字以内で入力してください。")
    private String meetingUrl;

    @Size(max = 255, message = "場所は255文字以内で入力してください。")
    private String location;

    public SelectionPlanningForm() {
    }

    // Optional deadline information

    private Long deadlineTodoId;

    @Size(max = 200, message = "提出・受検内容は200文字以内で入力してください。")
    private String deadlineTitle;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deadlineDate;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime deadlineTime;

    // Determine whether a schedule should be created
    public boolean hasSchedule() {
        return eventDate != null;
    }

    // Determine whether the schedule has only a date
    public boolean isDateOnly() {
        return hasSchedule() && startTime == null;
    }

    // Require a date when schedule details are provided
    @AssertTrue(message = "日程情報を登録する場合は、実施日を入力してください。")
    public boolean isScheduleDateValid() {

        if (hasSchedule()) {
            return true;
        }

        return startTime == null
                && endTime == null
                && !hasText(meetingUrl)
                && !hasText(location)
                && (!hasText(eventType)
                    || "AUTO".equals(eventType));
    }

    // Validate start and end times
    @AssertTrue(message = "終了時刻は開始時刻より後に設定してください。")
    public boolean isScheduleTimeValid() {

        if (endTime == null) {
            return true;
        }

        return startTime != null
                && endTime.isAfter(startTime);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    public String getStageName() {
        return stageName;
    }

    public void setStageName(String stageName) {
        this.stageName = stageName;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDateTime getResultAt() {
        return resultAt;
    }

    public void setResultAt(LocalDateTime resultAt) {
        this.resultAt = resultAt;
    }

    public String getRemarks() {
        return remarks;
    }

    public void setRemarks(String remarks) {
        this.remarks = remarks;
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

    // Determine whether a deadline should be registered
    public boolean hasDeadline() {
        return deadlineDate != null;
    }

    // Require a date when deadline information is provided
    @AssertTrue(message = "提出・受検期限の締切日を入力してください。")
    public boolean isDeadlineInputValid() {

        if (hasDeadline()) {
            return true;
        }

        return deadlineTodoId == null
                && deadlineTime == null
                && !hasText(deadlineTitle);
    }

    public Long getDeadlineTodoId() {
        return deadlineTodoId;
    }

    public void setDeadlineTodoId(Long deadlineTodoId) {
        this.deadlineTodoId = deadlineTodoId;
    }

    public String getDeadlineTitle() {
        return deadlineTitle;
    }

    public void setDeadlineTitle(String deadlineTitle) {
        this.deadlineTitle = deadlineTitle;
    }

    public LocalDate getDeadlineDate() {
        return deadlineDate;
    }

    public void setDeadlineDate(LocalDate deadlineDate) {
        this.deadlineDate = deadlineDate;
    }

    public LocalTime getDeadlineTime() {
        return deadlineTime;
    }

    public void setDeadlineTime(LocalTime deadlineTime) {
        this.deadlineTime = deadlineTime;
    }
}
