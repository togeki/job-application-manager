package com.togeki.jobmanager.experience;

import java.util.ArrayList;
import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class ExperiencePostForm {

    @NotBlank(message = "企業名を入力してください。")
    @Size(max = 200, message = "企業名は200文字以内で入力してください。")
    private String companyName;

    @Size(max = 253, message = "ドメイン名が長すぎます。")
    private String companyDomain;

    @Size(max = 150, message = "応募職種は150文字以内で入力してください。")
    private String positionName;

    @Min(value = 2000, message = "募集年度を確認してください。")
    @Max(value = 2100, message = "募集年度を確認してください。")
    private Short recruitmentYear;

    @NotBlank(message = "タイトルを入力してください。")
    @Size(max = 200, message = "タイトルは200文字以内で入力してください。")
    private String title;

    @NotBlank(message = "選考種別を選択してください。")
    @Pattern(
        regexp = "INTERVIEW|EXAM|BRIEFING|DOCUMENT|GROUP_DISCUSSION|OTHER",
        message = "選考種別が正しくありません。"
    )
    private String experienceType = "OTHER";

    // HTML month input: yyyy-MM
    @Pattern(
        regexp = "|[1-9][0-9]{3}-(0[1-9]|1[0-2])",
        message = "実施年月を確認してください。"
    )
    private String experiencedMonth;

    @Pattern(
        regexp = "|ONLINE|ONSITE|WEB_TEST|OTHER",
        message = "実施形式が正しくありません。"
    )
    private String format;

    @Min(value = 1, message = "所要時間は1分以上で入力してください。")
    @Max(value = 1440, message = "所要時間は1440分以内で入力してください。")
    private Integer durationMinutes;

    @Pattern(
        regexp = "|PASSED|FAILED|WAITING_RESULT",
        message = "選考結果が正しくありません。"
    )
    private String result;

    @Size(max = 10000, message = "共有内容は10000文字以内で入力してください。")
    private String content;

    @Size(max = 10000, message = "アドバイスは10000文字以内で入力してください。")
    private String advice;

    @NotNull
    @Size(max = 50, message = "質問は50件まで共有できます。")
    @Valid
    private List<@NotNull ExperiencePostQuestionForm> questions =
            new ArrayList<>();

    public ExperiencePostForm() {
    }

    public String getCompanyName() {
        return companyName;
    }

    public void setCompanyName(String companyName) {
        this.companyName = companyName;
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

    public void setRecruitmentYear(Short recruitmentYear) {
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

    public void setExperienceType(String experienceType) {
        this.experienceType = experienceType;
    }

    public String getExperiencedMonth() {
        return experiencedMonth;
    }

    public void setExperiencedMonth(String experiencedMonth) {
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

    public void setDurationMinutes(Integer durationMinutes) {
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

    public List<ExperiencePostQuestionForm> getQuestions() {
        return questions;
    }

    public void setQuestions(
            List<ExperiencePostQuestionForm> questions) {

        this.questions = questions;
    }
}
