package com.togeki.jobmanager.experience;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import org.springframework.format.annotation.DateTimeFormat;

public class ExperienceForm {

    @Positive(message = "選考ステップが正しくありません。")
    private Long selectionStageId;

    @Size(
        max = 200,
        message = "タイトルは200文字以内で入力してください。"
    )
    private String title;

    @Pattern(
        regexp = "|INTERVIEW|EXAM|BRIEFING|DOCUMENT|GROUP_DISCUSSION|OTHER",
        message = "選考種別が正しくありません。"
    )
    private String experienceType = "OTHER";

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate experiencedAt;

    @Pattern(
        regexp = "|ONLINE|ONSITE|WEB_TEST|OTHER",
        message = "実施形式が正しくありません。"
    )
    private String format;

    @Min(
        value = 1,
        message = "所要時間は1分以上で入力してください。"
    )
    @Max(
        value = 1440,
        message = "所要時間は1440分以内で入力してください。"
    )
    private Integer durationMinutes;

    @Size(
        max = 10000,
        message = "メモは10000文字以内で入力してください。"
    )
    private String content;

    @Size(
        max = 10000,
        message = "振り返りは10000文字以内で入力してください。"
    )
    private String reflection;

    // Structured questions and optional answers
    @NotNull
    @Size(
        max = 50,
        message = "質問は50件まで登録できます。"
    )
    @Valid
    private List<@NotNull ExperienceQuestionForm> questions =
            new ArrayList<>();

    public ExperienceForm() {
    }

    public Long getSelectionStageId() {
        return selectionStageId;
    }

    public void setSelectionStageId(
            Long selectionStageId) {

        this.selectionStageId = selectionStageId;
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

    public void setExperienceType(String experienceType) {
        this.experienceType = experienceType;
    }

    public LocalDate getExperiencedAt() {
        return experiencedAt;
    }

    public void setExperiencedAt(LocalDate experiencedAt) {
        this.experiencedAt = experiencedAt;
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

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public String getReflection() {
        return reflection;
    }

    public void setReflection(String reflection) {
        this.reflection = reflection;
    }

    public List<ExperienceQuestionForm> getQuestions() {
        return questions;
    }

    public void setQuestions(
            List<ExperienceQuestionForm> questions) {

        this.questions = questions;
    }
}
