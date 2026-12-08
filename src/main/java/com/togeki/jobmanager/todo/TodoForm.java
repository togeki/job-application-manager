package com.togeki.jobmanager.todo;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.LocalDateTime;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class TodoForm {

    @NotBlank(message = "タスク名を入力してください。")
    @Size(max = 200, message = "タスク名は200文字以内で入力してください。")
    private String title;

    @Size(max = 10000, message = "詳細は10000文字以内で入力してください。")
    private String description;

    private Long selectionStageId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate dueDate;

    @DateTimeFormat(pattern = "HH:mm")
    private LocalTime dueTime;

    // A due time requires a due date
    @AssertTrue(message = "締切時刻を設定する場合は、締切日を入力してください。")
    public boolean isDueInputValid() {

        return dueTime == null || dueDate != null;
    }

    // Determine whether only the due date is specified
    public boolean isDueDateOnly() {

        return dueDate != null && dueTime == null;
    }

    // Convert form values to the stored deadline
    public LocalDateTime toDueAt() {

        if (dueDate == null) {
            return null;
        }

        return dueTime == null
                ? dueDate.atStartOfDay()
                : dueDate.atTime(dueTime);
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

    public Long getSelectionStageId() {
        return selectionStageId;
    }

    public void setSelectionStageId(Long selectionStageId) {
        this.selectionStageId = selectionStageId;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public void setDueDate(LocalDate dueDate) {
        this.dueDate = dueDate;
    }

    public LocalTime getDueTime() {
        return dueTime;
    }

    public void setDueTime(LocalTime dueTime) {
        this.dueTime = dueTime;
    }
}
