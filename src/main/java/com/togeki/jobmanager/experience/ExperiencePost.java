package com.togeki.jobmanager.experience;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Objects;
import java.util.UUID;

import jakarta.persistence.*;

import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "experience_posts")
public class ExperiencePost {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Random identifier for the published snapshot
    @Column(
            name = "public_id",
            nullable = false,
            unique = true,
            updatable = false,
            length = 36)
    private String publicId;

    // Each private experience has at most one active post
    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "experience_id",
            nullable = false,
            unique = true,
            updatable = false)
    private SelectionExperience experience;

    // Published company information
    @Column(
            name = "company_name",
            nullable = false,
            length = 200)
    private String companyName;

    @Column(
            name = "company_name_normalized",
            nullable = false,
            length = 200)
    private String companyNameNormalized;

    @Column(
            name = "company_domain",
            length = 253)
    private String companyDomain;

    @Column(
            name = "position_name",
            length = 150)
    private String positionName;

    @Column(name = "recruitment_year")
    private Short recruitmentYear;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(
            name = "experience_type",
            nullable = false,
            length = 30)
    private String experienceType = "OTHER";

    // Store only the first day of the published month
    @Column(name = "experienced_month")
    private LocalDate experiencedMonth;

    @Column(length = 30)
    private String format;

    @Column(name = "duration_minutes")
    private Integer durationMinutes;

    // Optional result confirmed by the author
    @Column(length = 30)
    private String result;

    // Explicitly approved public experience content
    @Column(columnDefinition = "TEXT")
    private String content;

    // Advice written for other job applicants
    @Column(columnDefinition = "TEXT")
    private String advice;

    @CreationTimestamp
    @Column(
            name = "published_at",
            nullable = false,
            updatable = false)
    private LocalDateTime publishedAt;

    @UpdateTimestamp
    @Column(
            name = "updated_at",
            nullable = false)
    private LocalDateTime updatedAt;

    protected ExperiencePost() {
    }

    // Create a snapshot from an owned private experience
    public ExperiencePost(
            SelectionExperience experience) {

        this.experience =
                Objects.requireNonNull(experience);

        this.publicId =
                UUID.randomUUID().toString();
    }

    public Long getId() {
        return id;
    }

    public String getPublicId() {
        return publicId;
    }

    public SelectionExperience getExperience() {
        return experience;
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
    }

    public String getCompanyNameNormalized() {
        return companyNameNormalized;
    }

    public void setCompanyNameNormalized(
            String companyNameNormalized) {

        this.companyNameNormalized =
                companyNameNormalized;
    }

    public String getCompanyDomain() {
        return companyDomain;
    }

    public void setCompanyDomain(String companyDomain) {
        this.companyDomain = companyDomain;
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

    public void setRecruitmentYear(
            Short recruitmentYear) {

        this.recruitmentYear = recruitmentYear;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getExperienceType() {
        return experienceType;
    }

    public void setExperienceType(
            String experienceType) {

        this.experienceType = experienceType;
    }

    public LocalDate getExperiencedMonth() {
        return experiencedMonth;
    }

    public void setExperiencedMonth(
            LocalDate experiencedMonth) {

        this.experiencedMonth = experiencedMonth;
    }

    public String getFormat() {
        return format;
    }

    public void setFormat(String format) {
        this.format = format;
    }

    public Integer getDurationMinutes() {
        return durationMinutes;
    }

    public void setDurationMinutes(
            Integer durationMinutes) {

        this.durationMinutes = durationMinutes;
    }

    public String getResult() {
        return result;
    }

    public void setResult(String result) {
        this.result = result;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getAdvice() {
        return advice;
    }

    public void setAdvice(String advice) {
        this.advice = advice;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    // Update the timestamp when published questions change
    public void markUpdated() {
        this.updatedAt = LocalDateTime.now();
    }
}
