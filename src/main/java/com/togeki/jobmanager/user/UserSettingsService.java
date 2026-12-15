package com.togeki.jobmanager.user;

import java.nio.charset.StandardCharsets;

import java.time.LocalDateTime;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.attachment.AttachmentRepository;
import com.togeki.jobmanager.attachment.AttachmentUploadValidator;

import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserSettingsService {

    private final UserRepository userRepository;
    private final CurrentUserService currentUserService;
    private final PasswordEncoder passwordEncoder;
    private final AttachmentRepository attachmentRepository;

    public UserSettingsService(
            UserRepository userRepository,
            CurrentUserService currentUserService,
            PasswordEncoder passwordEncoder,
            AttachmentRepository attachmentRepository) {

        this.userRepository = userRepository;
        this.currentUserService = currentUserService;
        this.passwordEncoder = passwordEncoder;
        this.attachmentRepository = attachmentRepository;
    }


    // Expose only non-sensitive account information
    public record SettingsView(
            String displayName,
            String email,
            LocalDateTime createdAt,
            long usedBytes,
            long maxBytes) {

        public long remainingBytes() {

            return Math.max(
                    0L,
                    maxBytes - usedBytes);
        }
    }


    // 1. Load the current user's settings
    @Transactional(readOnly = true)
    public SettingsView findSettings() {

        Long userId =
                currentUserService.requireUserId();

        AppUser account =
                userRepository.findById(userId)
                        .orElseThrow(this::accountNotFound);

        long usedBytes =
                attachmentRepository
                    .sumSizeBytesByUserId(userId);

        return new SettingsView(
                account.getDisplayName(),
                account.getEmail(),
                account.getCreatedAt(),
                usedBytes,
                AttachmentUploadValidator.MAX_USER_BYTES);
    }


    // 2. Change the current user's display name
    @Transactional
    public void updateDisplayName(String displayName) {

        Long userId =
                currentUserService.requireUserId();

        String normalized =
                displayName == null
                    ? ""
                    : displayName.strip();

        if (normalized.isBlank()) {

            throw new IllegalArgumentException(
                    "表示名を入力してください。");
        }

        if (normalized.length() > 100) {

            throw new IllegalArgumentException(
                    "表示名は100文字以内で入力してください。");
        }

        if (normalized.codePoints().anyMatch(
                cp -> Character.isISOControl(cp)
                    || Character.getType(cp)
                        == Character.FORMAT)) {

            throw new IllegalArgumentException(
                    "表示名に使用できない文字が含まれています。");
        }

        AppUser account =
                userRepository.findByIdForUpdate(userId)
                        .orElseThrow(this::accountNotFound);

        account.changeDisplayName(normalized);

        userRepository.saveAndFlush(account);
    }


    // 3. Change the current user's password
    @Transactional
    public void changePassword(
            String currentPassword,
            String newPassword,
            String confirmPassword) {

        Long userId =
                currentUserService.requireUserId();

        validatePasswords(
                currentPassword,
                newPassword,
                confirmPassword);

        // Serialize concurrent password changes
        AppUser account =
                userRepository.findByIdForUpdate(userId)
                        .orElseThrow(this::accountNotFound);

        if (!passwordEncoder.matches(
                currentPassword,
                account.getPasswordHash())) {

            throw new IllegalArgumentException(
                    "現在のパスワードが正しくありません。");
        }

        if (currentPassword.equals(newPassword)) {

            throw new IllegalArgumentException(
                    "現在とは異なるパスワードを設定してください。");
        }

        String newHash =
                passwordEncoder.encode(newPassword);

        account.changePasswordHash(newHash);

        userRepository.saveAndFlush(account);
    }


    private void validatePasswords(
            String currentPassword,
            String newPassword,
            String confirmPassword) {

        if (currentPassword == null
                || currentPassword.isBlank()
                || utf8Length(currentPassword) > 72) {

            throw new IllegalArgumentException(
                    "現在のパスワードを確認してください。");
        }

        if (newPassword == null
                || newPassword.isBlank()
                || newPassword.length() < 12
                || utf8Length(newPassword) > 72) {

            throw new IllegalArgumentException(
                    "新しいパスワードは12文字以上、"
                    + "72バイト以内で入力してください。");
        }

        if (!newPassword.equals(confirmPassword)) {

            throw new IllegalArgumentException(
                    "新しいパスワードが一致していません。");
        }
    }


    private int utf8Length(String value) {

        return value.getBytes(
                StandardCharsets.UTF_8).length;
    }


    private NoSuchElementException accountNotFound() {

        return new NoSuchElementException(
                "User account not found.");
    }
}
