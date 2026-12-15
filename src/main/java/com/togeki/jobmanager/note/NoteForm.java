package com.togeki.jobmanager.note;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class NoteForm {

    @NotBlank(message = "タイトルを入力してください。")
    @Size(
        max = 200,
        message = "タイトルは200文字以内で入力してください。")
    private String title;

    @Size(
        max = 10000,
        message = "内容は10000文字以内で入力してください。")
    private String content;

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }
}
