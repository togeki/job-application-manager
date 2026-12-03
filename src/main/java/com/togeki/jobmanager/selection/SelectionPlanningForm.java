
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

    private boolean addSchedule = false;

    @Pattern(
        regexp = "INTERVIEW|EXAM|BRIEFING|OTHER",
        message = "日程種別が正しくありません。"
    )
    private String eventType = "INTERVIEW";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate eventDate;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime startTime;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime endTime;

    private boolean dateOnly = false;

    @Size(max = 2048, message = "URLは2048文字以内で入力してください。")
    private String meetingUrl;

    @Size(max = 255, message = "場所は255文字以内で入力してください。")
    private String location;

    public SelectionPlanningForm() {
    }

    // Validate the optional schedule date
    @AssertTrue(message = "実施日を入力してください。")
    public boolean isScheduleDateValid() {

        return !addSchedule || eventDate != null;
    }

    // Validate the optional schedule type
    @AssertTrue(message = "日程種別を選択してください。")
    public boolean isScheduleTypeValid() {

        return !addSchedule ||
                (eventType != null && !eventType.isBlank());
    }

    // Validate the optional schedule time
    @AssertTrue(message = "開始時刻と終了時刻を確認してください。")
    public boolean isScheduleTimeValid() {

        if (!addSchedule || dateOnly) {
            return true;
        }

        if (startTime == null) {
            return false;
        }

        return endTime == null ||
                endTime.isAfter(startTime);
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

    public boolean isAddSchedule() {
        return addSchedule;
    }

    public void setAddSchedule(boolean addSchedule) {
        this.addSchedule = addSchedule;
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
