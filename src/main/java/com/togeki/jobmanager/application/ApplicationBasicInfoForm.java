
package com.togeki.jobmanager.application;

import java.time.LocalDate;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class ApplicationBasicInfoForm {

    // Company information

    @NotBlank(message = "企業名を入力してください。")
    @Size(max = 200, message = "企業名は200文字以内で入力してください。")
    private String companyName;

    @Size(max = 100, message = "業種は100文字以内で入力してください。")
    private String industry;

    @Size(max = 2048, message = "URLが長すぎます。")
    private String websiteUrl;

    // Application information

    @NotBlank(message = "応募職種を入力してください。")
    @Size(max = 150, message = "応募職種は150文字以内で入力してください。")
    private String positionName;

    @Min(value = 2000, message = "募集年度を確認してください。")
    @Max(value = 2100, message = "募集年度を確認してください。")
    private Short recruitmentYear;

    @Size(max = 2048, message = "URLが長すぎます。")
    private String jobPostingUrl;

    @NotBlank(message = "応募状況を選択してください。")
    @Pattern(
        regexp = "CONSIDERING|APPLIED|SCREENING|OFFER|REJECTED|WITHDRAWN",
        message = "応募状況が正しくありません。"
    )
    private String status;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate appliedAt;

    public ApplicationBasicInfoForm() {
    }

    // Initialize the form from an existing application
    public static ApplicationBasicInfoForm from(
            Application jobApplication) {

        ApplicationBasicInfoForm form =
                new ApplicationBasicInfoForm();

        form.setCompanyName(
                jobApplication.getCompany().getName());

        form.setIndustry(
                jobApplication.getCompany().getIndustry());

        form.setWebsiteUrl(
                jobApplication.getCompany().getWebsiteUrl());

        form.setPositionName(
                jobApplication.getPositionName());

        form.setRecruitmentYear(
                jobApplication.getRecruitmentYear());

        form.setJobPostingUrl(
                jobApplication.getJobPostingUrl());

        form.setStatus(
                jobApplication.getStatus());

        form.setAppliedAt(
                jobApplication.getAppliedAt());

        return form;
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
