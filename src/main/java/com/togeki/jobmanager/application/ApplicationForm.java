
package com.togeki.jobmanager.application;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class ApplicationForm {

    // Company
    @NotNull(message = "企業を選択してください。")
    private Long companyId;

    // Position
    @NotBlank(message = "応募職種を入力してください。")
    @Size(max = 150, message = "応募職種は150文字以内で入力してください。")
    private String positionName;

    // Recruitment year
    @Min(value = 2000, message = "募集年度を確認してください。")
    @Max(value = 2100, message = "募集年度を確認してください。")
    private Short recruitmentYear;

    // Job posting URL
    @Size(max = 2048, message = "URLが長すぎます。")
    private String jobPostingUrl;

    // Application status
    @NotBlank(message = "応募状況を選択してください。")
    @Pattern(
        regexp = "CONSIDERING|APPLIED|SCREENING|OFFER|REJECTED|WITHDRAWN",
        message = "応募状況が正しくありません。"
    )
    private String status = "CONSIDERING";

    // Application date
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate appliedAt;

    public ApplicationForm() {
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public String getPositionName() {
        return positionName;
    }

    public void setPositionName(String positionName) {
        this.positionName = positionName;
    }

    public Short getRecruitmentYear() {
        return recruitmentYear;
    }

    public void setRecruitmentYear(Short recruitmentYear) {
        this.recruitmentYear = recruitmentYear;
    }

    public String getJobPostingUrl() {
        return jobPostingUrl;
    }

    public void setJobPostingUrl(String jobPostingUrl) {
        this.jobPostingUrl = jobPostingUrl;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public LocalDate getAppliedAt() {
        return appliedAt;
    }

    public void setAppliedAt(LocalDate appliedAt) {
        this.appliedAt = appliedAt;
    }
}
