
package com.togeki.jobmanager.selection;

import java.time.LocalDateTime;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class SelectionStageForm {

    // Stage name
    @NotBlank(message = "選考ステップ名を入力してください。")
    @Size(max = 100, message = "ステップ名は100文字以内で入力してください。")
    private String stageName;

    // Display order
    @NotNull(message = "表示順を入力してください。")
    @Min(value = 1, message = "表示順は1以上にしてください。")
    private Integer sortOrder;

    // Stage status
    @NotBlank(message = "選考状況を選択してください。")
    @Pattern(
        regexp = "PENDING|IN_PROGRESS|WAITING_RESULT|PASSED|FAILED|SKIPPED",
        message = "選考状況が正しくありません。"
    )
    private String status = "PENDING";

    // Date and time when result was confirmed
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime resultAt;

    // Remarks
    @Size(max = 10000, message = "備考は10000文字以内で入力してください。")
    private String remarks;

    public SelectionStageForm() {
    }

    public String getStageName() {
        return stageName;
    }

    public void setStageName(String stageName) {
        this.stageName = stageName;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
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
}
