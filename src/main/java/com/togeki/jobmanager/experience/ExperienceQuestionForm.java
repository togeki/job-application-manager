package com.togeki.jobmanager.experience;

import jakarta.validation.constraints.Size;

public class ExperienceQuestionForm {

    @Size(
        max = 2000,
        message = "質問は2000文字以内で入力してください。"
    )
    private String question;

    @Size(
        max = 4000,
        message = "回答は4000文字以内で入力してください。"
    )
    private String answer;

    public ExperienceQuestionForm() {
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
}
