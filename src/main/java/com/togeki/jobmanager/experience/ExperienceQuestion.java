package com.togeki.jobmanager.experience;

import jakarta.persistence.*;

@Entity
@Table(name = "experience_questions")
public class ExperienceQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    // Parent selection experience
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "experience_id",
            nullable = false,
            updatable = false)
    private SelectionExperience experience;

    // Question asked during the selection process
    @Column(nullable = false, columnDefinition = "TEXT")
    private String question;

    // Optional private answer
    @Column(columnDefinition = "TEXT")
    private String answer;

    // Display order within the experience
    @Column(name = "sort_order", nullable = false)
    private Integer sortOrder;

    public ExperienceQuestion() {
    }

    public Long getId() {
        return id;
    }

    public SelectionExperience getExperience() {
        return experience;
    }

    public void setExperience(
            SelectionExperience experience) {

        this.experience = experience;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }

    public String getAnswer() {
        return answer;
    }

    public void setAnswer(String answer) {
        this.answer = answer;
    }

    public Integer getSortOrder() {
        return sortOrder;
    }

    public void setSortOrder(Integer sortOrder) {
        this.sortOrder = sortOrder;
    }
}
