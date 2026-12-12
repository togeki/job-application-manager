package com.togeki.jobmanager.user;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public class RegistrationForm {

    @NotBlank(
        message = "表示名を入力してください。")
    @Size(
        max = 100,
        message = "表示名は100文字以内で入力してください。")
    private String displayName;

    @NotBlank(
        message = "メールアドレスを入力してください。")
    @Email(
        message = "メールアドレスの形式が正しくありません。")
    @Pattern(
        regexp = "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$",
        message = "メールアドレスの形式を確認してください。")
    @Size(
        max = 254,
        message = "メールアドレスが長すぎます。")
    private String email;

    @NotBlank(
        message = "パスワードを入力してください。")
    @Size(
        min = 12,
        max = 72,
        message = "パスワードは12文字以上で入力してください（最大72文字）。")
    private String password;

    @NotBlank(
        message = "確認用パスワードを入力してください。")
    @Size(
        max = 72,
        message = "確認用パスワードが長すぎます。")
    private String confirmPassword;

    // BCrypt accepts at most 72 UTF-8 bytes
    @AssertTrue(
        message = "パスワードは72バイト以内で入力してください。")
    public boolean isPasswordBytesValid() {

        return password == null
                || password.getBytes(
                    StandardCharsets.UTF_8).length <= 72;
    }

    // Verify password confirmation
    @AssertTrue(
        message = "パスワードが一致していません。")
    public boolean isPasswordMatch() {

        return password == null
                || confirmPassword == null
                || password.equals(confirmPassword);
    }

    public String getDisplayName() {

        return displayName;
    }

    public void setDisplayName(String displayName) {

        this.displayName = displayName == null
                ? null
                : displayName.strip();
    }

    public String getEmail() {

        return email;
    }

    public void setEmail(String email) {

        this.email = email == null
                ? null
                : email.strip()
                    .toLowerCase(Locale.ROOT);
    }

    public String getPassword() {

        return password;
    }

    public void setPassword(String password) {

        this.password = password;
    }

    public String getConfirmPassword() {

        return confirmPassword;
    }

    public void setConfirmPassword(
            String confirmPassword) {

        this.confirmPassword = confirmPassword;
    }
}
