package com.togeki.jobmanager.experience;

import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.ApplicationService;

import jakarta.validation.Valid;

import org.springframework.beans.InvalidPropertyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/applications/{applicationId}/experiences")
public class ExperienceController {

    private final ExperienceService experienceService;
    private final ApplicationService applicationService;

    public ExperienceController(
            ExperienceService experienceService,
            ApplicationService applicationService) {

        this.experienceService = experienceService;
        this.applicationService = applicationService;
    }

    // Restrict form binding to editable fields
    @InitBinder("experienceForm")
    public void configureExperienceBinding(
            WebDataBinder binder) {

        binder.setAutoGrowCollectionLimit(50);

        binder.setAllowedFields(
                "selectionStageId",
                "title",
                "experienceType",
                "experiencedAt",
                "format",
                "durationMinutes",
                "content",
                "reflection",
                "questions[*].question",
                "questions[*].answer");
    }

    // Reject malformed indexed form properties
    @ExceptionHandler(InvalidPropertyException.class)
    public ResponseEntity<Void> invalidFormProperty() {

        return ResponseEntity.badRequest().build();
    }

    // Create or update a private experience
    @PostMapping({
            "",
            "/{experienceId}"
    })
    public String save(
            @PathVariable Long applicationId,
            @PathVariable(required = false)
            Long experienceId,

            @Valid @ModelAttribute("experienceForm")
            ExperienceForm form,

            BindingResult result,
            RedirectAttributes redirectAttributes) {

        try {

            // Check ownership even when the form is invalid
            applicationService.findById(applicationId);

            if (experienceId != null) {

                experienceService.findById(
                        applicationId,
                        experienceId);
            }

            if (!result.hasErrors()) {

                if (experienceId == null) {

                    experienceService.create(
                            applicationId,
                            form);

                } else {

                    experienceService.update(
                            applicationId,
                            experienceId,
                            form);
                }
            }

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Experience or application not found",
                    ex);

        } catch (IllegalArgumentException ex) {

            result.reject(
                    "invalidExperience",
                    ex.getMessage());
        }

        // Restore the submitted form after validation errors
        if (result.hasErrors()) {

            redirectAttributes.addFlashAttribute(
                    "experienceForm",
                    form);

            redirectAttributes.addFlashAttribute(
                    BindingResult.MODEL_KEY_PREFIX
                            + "experienceForm",
                    result);

            redirectAttributes.addFlashAttribute(
                    "experienceDialogOpen",
                    true);

            if (experienceId != null) {

                redirectAttributes.addFlashAttribute(
                        "experienceEditId",
                        experienceId);
            }

            return detailRedirect(applicationId);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                experienceId == null
                        ? "選考体験を記録しました。"
                        : "選考体験を更新しました。");

        return detailRedirect(applicationId);
    }

    // Delete a private experience
    @PostMapping("/{experienceId}/delete")
    public String delete(
            @PathVariable Long applicationId,
            @PathVariable Long experienceId,
            RedirectAttributes redirectAttributes) {

        try {

            experienceService.delete(
                    applicationId,
                    experienceId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Experience not found",
                    ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "選考体験を削除しました。");

        return detailRedirect(applicationId);
    }

    // Return to the experience tab without a separate page
    private String detailRedirect(Long applicationId) {

        return "redirect:/applications/"
                + applicationId
                + "#experience";
    }
}
