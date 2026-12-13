package com.togeki.jobmanager.experience;

import jakarta.validation.constraints.Size;

public class ExperiencePostQuestionForm {

    // Questions are not shared unless explicitly selected
    private boolean selected;

    @Size(
        max = 2000,
        message = "質問は2000文字以内で入力してください。"
    )
    private String question;

    public ExperiencePostQuestionForm() {
    }

    public boolean isSelected() {
        return selected;
    }

    public void setSelected(boolean selected) {
        this.selected = selected;
    }

    public String getQuestion() {
        return question;
    }

    public void setQuestion(String question) {
        this.question = question;
    }
}
