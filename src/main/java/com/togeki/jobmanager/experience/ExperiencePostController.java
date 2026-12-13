package com.togeki.jobmanager.experience;

import java.time.Instant;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.UUID;

import com.togeki.jobmanager.user.CurrentUserService;

import jakarta.servlet.http.HttpSession;
import jakarta.validation.Valid;

import org.springframework.beans.InvalidPropertyException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import org.springframework.web.util.WebUtils;

@Controller
@RequestMapping(
    "/applications/{applicationId}/experiences/{experienceId}/share"
)
public class ExperiencePostController {

    private static final String PREVIEW_SESSION_KEY =
            "jobmanager.experiencePostPreview";

    private static final long PREVIEW_TTL_SECONDS = 600;

    private final ExperiencePostService postService;
    private final ExperienceService experienceService;
    private final CurrentUserService currentUserService;
    private final Object previewMutex = new Object();

    public ExperiencePostController(
            ExperiencePostService postService,
            ExperienceService experienceService,
            CurrentUserService currentUserService) {

        this.postService = postService;
        this.experienceService = experienceService;
        this.currentUserService = currentUserService;
    }


    // A single pending preview stored in the server session
    private record PendingPreview(
            String token,
            Long userId,
            Long applicationId,
            Long experienceId,
            Instant expiresAt,
            ExperiencePostForm form,
            ExperiencePostService.Preview preview) {
    }


    // Allow only shareable form fields
    @InitBinder("shareForm")
    public void configureBinding(WebDataBinder binder) {

        binder.setAutoGrowCollectionLimit(50);

        binder.setAllowedFields(
                "companyName",
                "companyDomain",
                "positionName",
                "recruitmentYear",
                "title",
                "experienceType",
                "experiencedMonth",
                "format",
                "durationMinutes",
                "result",
                "content",
                "advice",
                "questions[*].selected",
                "questions[*].question");
    }


    @ExceptionHandler(NoSuchElementException.class)
    public ResponseEntity<Void> notFound() {

        return ResponseEntity
                .status(HttpStatus.NOT_FOUND)
                .build();
    }


    @ExceptionHandler(InvalidPropertyException.class)
    public ResponseEntity<Void> invalidFormProperty() {

        return ResponseEntity.badRequest().build();
    }


    // 1. Open the sharing editor
    @PostMapping("/edit")
    public String edit(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        ExperiencePostForm form =
                postService.createDraft(
                        applicationId,
                        experienceId);

        // Opening a new editor invalidates the old preview
        clearPendingPreview(session);

        flashEditor(
                redirectAttributes,
                experienceId,
                form);

        return detailRedirect(applicationId);
    }


    // 2. Validate and prepare a server-side preview
    @PostMapping("/preview")
    public String preview(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,

            @Valid @ModelAttribute("shareForm")
            ExperiencePostForm form,

            BindingResult result,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        // Check ownership even when submitted input is invalid
        experienceService.findById(
                applicationId,
                experienceId);

        clearPendingPreview(session);

        if (!result.hasErrors()) {

            try {

                ExperiencePostService.Preview preview =
                        postService.preparePreview(
                                applicationId,
                                experienceId,
                                form);

                PendingPreview pending =
                        new PendingPreview(
                            UUID.randomUUID().toString(),
                            currentUserService.requireUserId(),
                            applicationId,
                            experienceId,
                            Instant.now().plusSeconds(
                                    PREVIEW_TTL_SECONDS),
                            form,
                            preview);

                    synchronized (previewMutex) {

                    session.setAttribute(
                            PREVIEW_SESSION_KEY,
                            pending);
                }

                redirectAttributes.addFlashAttribute(
                        "shareExperienceId",
                        experienceId);

                redirectAttributes.addFlashAttribute(
                        "shareSnapshot",
                        preview.getSnapshot());

                redirectAttributes.addFlashAttribute(
                        "sharePreviewUpdate",
                        preview.isUpdate());

                redirectAttributes.addFlashAttribute(
                        "shareToken",
                        pending.token());

                return detailRedirect(applicationId);

            } catch (IllegalArgumentException ex) {

                result.reject(
                        "invalidShareContent",
                        ex.getMessage());
            }
        }

        // Restore the submitted form after validation errors
        flashEditor(
                redirectAttributes,
                experienceId,
                form);

        redirectAttributes.addFlashAttribute(
                BindingResult.MODEL_KEY_PREFIX + "shareForm",
                result);

        return detailRedirect(applicationId);
    }


    // 3. Publish the exact server-side preview
    @PostMapping("/publish")
    public String publish(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,

            @RequestParam(defaultValue = "")
            String token,

            @RequestParam(defaultValue = "false")
            boolean confirmed,

            HttpSession session,
            RedirectAttributes redirectAttributes) {

        experienceService.findById(
                applicationId,
                experienceId);

        PendingPreview pending = consumePreview(
                session,
                applicationId,
                experienceId,
                token);

        if (pending == null) {

            flashExpiredPreview(redirectAttributes);

            return detailRedirect(applicationId);
        }

        if (!confirmed) {

            flashEditor(
                    redirectAttributes,
                    experienceId,
                    pending.form());

            redirectAttributes.addFlashAttribute(
                    "shareError",
                    "共有内容を確認してから共有してください。");

            return detailRedirect(applicationId);
        }

        try {

            postService.publish(
                    applicationId,
                    experienceId,
                    pending.preview(),
                    true);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    pending.preview().isUpdate()
                        ? "共有内容を更新しました。"
                        : "選考体験を匿名で共有しました。");

        } catch (IllegalStateException ex) {

            // The published snapshot changed after preview
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "共有内容が変更されました。もう一度編集してください。");

        } catch (DataIntegrityViolationException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "共有できませんでした。もう一度お試しください。");
        }

        return detailRedirect(applicationId);
    }


    // 4. Return to the original sharing form
    @PostMapping("/back")
    public String back(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,

            @RequestParam(defaultValue = "")
            String token,

            HttpSession session,
            RedirectAttributes redirectAttributes) {

        experienceService.findById(
                applicationId,
                experienceId);

        PendingPreview pending = consumePreview(
                session,
                applicationId,
                experienceId,
                token);

        if (pending == null) {

            flashExpiredPreview(redirectAttributes);

        } else {

            flashEditor(
                    redirectAttributes,
                    experienceId,
                    pending.form());
        }

        return detailRedirect(applicationId);
    }


    // 5. Cancel the pending preview without publishing
    @PostMapping("/cancel")
    public String cancel(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,

            @RequestParam(defaultValue = "")
            String token,

            HttpSession session,
            RedirectAttributes redirectAttributes) {

        experienceService.findById(
                applicationId,
                experienceId);

        consumePreview(
                session,
                applicationId,
                experienceId,
                token);

        return detailRedirect(applicationId);
    }


    // 6. Withdraw an existing shared snapshot
    @PostMapping("/withdraw")
    public String withdraw(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,
            HttpSession session,
            RedirectAttributes redirectAttributes) {

        postService.withdraw(
                applicationId,
                experienceId);

        // Invalidate a pending preview of this experience
        clearMatchingPreview(
                session,
                applicationId,
                experienceId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "選考体験の共有を解除しました。");

        return detailRedirect(applicationId);
    }


    // Store the form for the redirected application page
    private void flashEditor(
            RedirectAttributes attributes,
            Long experienceId,
            ExperiencePostForm form) {

        attributes.addFlashAttribute(
                "shareExperienceId",
                experienceId);

        attributes.addFlashAttribute(
                "shareForm",
                form);
    }


    private void flashExpiredPreview(
            RedirectAttributes attributes) {

        attributes.addFlashAttribute(
                "errorMessage",
                "共有内容の確認期限が切れたか、無効になりました。もう一度編集してください。");
    }


    // Atomically validate and consume a preview token
    private PendingPreview consumePreview(
            HttpSession session,
            Long applicationId,
            Long experienceId,
            String token) {

        Long userId =
                currentUserService.requireUserId();

        synchronized (previewMutex) {

            Object value =
                    session.getAttribute(
                            PREVIEW_SESSION_KEY);

            if (!(value instanceof PendingPreview pending)) {

                return null;
            }

            if (!Instant.now().isBefore(
                    pending.expiresAt())) {

                session.removeAttribute(
                        PREVIEW_SESSION_KEY);

                return null;
            }

            if (!Objects.equals(
                        pending.userId(), userId)
                    || !Objects.equals(
                        pending.applicationId(), applicationId)
                    || !Objects.equals(
                        pending.experienceId(), experienceId)
                    || !Objects.equals(
                        pending.token(), token)) {

                return null;
            }

            // A valid token can be consumed only once
            session.removeAttribute(
                    PREVIEW_SESSION_KEY);

            return pending;
        }
    }


    private void clearPendingPreview(
            HttpSession session) {

        synchronized (previewMutex) {

            session.removeAttribute(
                    PREVIEW_SESSION_KEY);
        }
    }


    private void clearMatchingPreview(
            HttpSession session,
            Long applicationId,
            Long experienceId) {

        Long userId =
                currentUserService.requireUserId();

        synchronized (previewMutex) {

            Object value =
                    session.getAttribute(
                            PREVIEW_SESSION_KEY);

            if (value instanceof PendingPreview pending
                    && Objects.equals(
                        pending.userId(), userId)
                    && Objects.equals(
                        pending.applicationId(), applicationId)
                    && Objects.equals(
                        pending.experienceId(), experienceId)) {

                session.removeAttribute(
                        PREVIEW_SESSION_KEY);
            }
        }
    }


    private String detailRedirect(
            Long applicationId) {

        return "redirect:/applications/"
                + applicationId
                + "#experience";
    }
}
