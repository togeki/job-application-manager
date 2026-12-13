package com.togeki.jobmanager.experience;

import java.util.Objects;

import jakarta.persistence.*;

@Entity
@Table(name = "experience_post_questions")
public class ExperiencePostQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Required published snapshot association
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "post_id",
            nullable = false,
            updatable = false)
    private ExperiencePost post;

    // Independently approved question text
    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    protected ExperiencePostQuestion() {
    }

    public ExperiencePostQuestion(
            ExperiencePost post) {

        this.post = Objects.requireNonNull(post);
    }

    public Long getId() {
        return id;
    }

    public ExperiencePost getPost() {
        return post;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
