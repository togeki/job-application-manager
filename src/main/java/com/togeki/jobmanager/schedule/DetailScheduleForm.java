
package com.togeki.jobmanager.schedule;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class DetailScheduleForm {

    @NotBlank(message = "日程タイトルを入力してください。")
    @Size(max = 200, message = "タイトルは200文字以内で入力してください。")
    private String title;

    @NotBlank(message = "日程種別を選択してください。")
    @Pattern(
        regexp = "INTERVIEW|EXAM|BRIEFING|OTHER",
        message = "日程種別が正しくありません。"
    )
    private String eventType = "OTHER";

    @NotNull(message = "実施日を入力してください。")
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

    // Determine whether the event has only a date
    public boolean isDateOnly() {
        return startTime == null;
    }

    // Validate the optional time range
    @AssertTrue(message = "開始時刻と終了時刻を確認してください。")
    public boolean isTimeInputValid() {

        if (endTime == null) {
            return true;
        }

        return startTime != null
                && endTime.isAfter(startTime);
    }

    // Convert the date and optional start time
    public LocalDateTime toStartAt() {

        return isDateOnly()
                ? eventDate.atStartOfDay()
                : eventDate.atTime(startTime);
    }

    // Convert the optional end time
    public LocalDateTime toEndAt() {

        return endTime == null
                ? null
                : eventDate.atTime(endTime);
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
