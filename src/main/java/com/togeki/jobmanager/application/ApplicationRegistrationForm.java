
package com.togeki.jobmanager.application;

import java.time.LocalDate;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class ApplicationRegistrationForm {

    // Optional existing company
    private Long companyId;

    // New company information
    @Size(max = 200, message = "企業名は200文字以内で入力してください。")
    private String companyName;

    @Size(max = 100, message = "業種は100文字以内で入力してください。")
    private String industry;

    @Size(max = 2048, message = "URLは2048文字以内で入力してください。")
    private String websiteUrl;

    // Application information
    @NotBlank(message = "応募職種を入力してください。")
    @Size(max = 150, message = "応募職種は150文字以内で入力してください。")
    private String positionName;

    @Min(value = 2000, message = "募集年度を確認してください。")
    @Max(value = 2100, message = "募集年度を確認してください。")
    private Short recruitmentYear;

    @Size(max = 2048, message = "URLは2048文字以内で入力してください。")
    private String jobPostingUrl;

    @NotBlank(message = "応募状況を選択してください。")
    @Pattern(
        regexp = "CONSIDERING|APPLIED|SCREENING|OFFER|REJECTED|WITHDRAWN",
        message = "応募状況が正しくありません。"
    )
    private String status = "CONSIDERING";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate appliedAt;

    // Require a company name when creating a new company
    @AssertTrue(message = "企業を選択するか、新しい企業名を入力してください。")
    public boolean isCompanyInputValid() {

        return companyId != null ||
                (companyName != null && !companyName.isBlank());
    }

    public Long getCompanyId() {
        return companyId;
    }

    public void setCompanyId(Long companyId) {
        this.companyId = companyId;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public String getWebsiteUrl() {
        return websiteUrl;
    }

    public void setWebsiteUrl(String websiteUrl) {
        this.websiteUrl = websiteUrl;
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
