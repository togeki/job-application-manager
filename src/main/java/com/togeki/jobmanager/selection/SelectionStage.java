
package com.togeki.jobmanager.selection;

import java.time.LocalDateTime;

import com.togeki.jobmanager.application.Application;

import jakarta.persistence.*;

@Entity
@Table(name = "selection_stages")
public class SelectionStage {

    // Primary key
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Many stages belong to one application
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false)
    private Application application;

    // Stage name, e.g. 書類選考, 一次面接
    @Column(name = "stage_name", nullable = false, length = 100)
    private String stageName;

    // Display order
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    // Stage status
    @Column(name = "status", nullable = false, length = 30)
    private String status = "PENDING";

    // Date and time when result was confirmed
    @Column(name = "result_at")
    private LocalDateTime resultAt;

    // Remarks
    @Column(name = "remarks", columnDefinition = "TEXT")
    private String remarks;

    public SelectionStage() {
    }

    public Long getId() {
        return id;
    }

    public Application getApplication() {
        return application;
    }

    public void setApplication(Application application) {
        this.application = application;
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
