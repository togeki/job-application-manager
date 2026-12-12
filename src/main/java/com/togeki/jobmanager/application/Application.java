
package com.togeki.jobmanager.application;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.togeki.jobmanager.company.Company;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "applications")
public class Application {

    // Primary key
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    // Owner of the application record
    @Column(name = "user_id",
            nullable = false,
            updatable = false)
    private Long userId;

    // Many applications can belong to one company
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    // Position name
    @Column(name = "position_name", nullable = false, length = 150)
    private String positionName;

    // Recruitment year (SMALLINT)
    @Column(name = "recruitment_year")
    private Short recruitmentYear;

    // Job posting URL
    @Column(name = "job_posting_url", length = 2048)
    private String jobPostingUrl;

    // Application status
    @Column(name = "status", nullable = false, length = 30)
    private String status = "CONSIDERING";

    // Application submission date
    @Column(name = "applied_at")
    private LocalDate appliedAt;

    // Creation timestamp
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    // Last updated timestamp
    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    public Application() {
    }

    // Create an application owned by an authenticated user
    public Application(Long userId) {

        this.userId =
                java.util.Objects.requireNonNull(userId);
    }

    public Long getUserId() {

        return userId;
    }
    
    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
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

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}