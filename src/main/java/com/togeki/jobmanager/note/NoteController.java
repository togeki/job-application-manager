package com.togeki.jobmanager.note;

import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.ApplicationService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/applications/{applicationId}/notes")
public class NoteController {

    private final NoteService noteService;
    private final ApplicationService applicationService;

    public NoteController(
            NoteService noteService,
            ApplicationService applicationService) {

        this.noteService = noteService;
        this.applicationService = applicationService;
    }

    // Restrict binding to editable fields
    @InitBinder("noteForm")
    public void configureNoteBinding(
            WebDataBinder binder) {

        binder.setAllowedFields(
                "title",
                "content");
    }

    // Create or update a private note
    @PostMapping({
            "",
            "/{noteId}"
    })
    public String save(
            @PathVariable Long applicationId,

            @PathVariable(required = false)
            Long noteId,

            @Valid @ModelAttribute("noteForm")
            NoteForm form,

            BindingResult result,
            RedirectAttributes redirectAttributes) {

        try {

            // Verify ownership even if validation fails
            applicationService.findById(applicationId);

            if (noteId != null) {

                noteService.findById(
                        applicationId,
                        noteId);
            }

            if (!result.hasErrors()) {

                if (noteId == null) {

                    noteService.create(
                            applicationId,
                            form);

                } else {

                    noteService.update(
                            applicationId,
                            noteId,
                            form);
                }
            }

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Note or application not found",
                    ex);

        } catch (IllegalArgumentException ex) {

            result.reject(
                    "invalidNote",
                    ex.getMessage());
        }

        // Reopen the editor with the submitted values
        if (result.hasErrors()) {

            redirectAttributes.addFlashAttribute(
                    "noteForm",
                    form);

            redirectAttributes.addFlashAttribute(
                    BindingResult.MODEL_KEY_PREFIX
                            + "noteForm",
                    result);

            redirectAttributes.addFlashAttribute(
                    "noteDialogOpen",
                    true);

            if (noteId != null) {

                redirectAttributes.addFlashAttribute(
                        "noteEditId",
                        noteId);
            }

            return detailRedirect(applicationId);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                noteId == null
                    ? "ノートを作成しました。"
                    : "ノートを更新しました。");

        return detailRedirect(applicationId);
    }

    // Delete an owned note
    @PostMapping("/{noteId}/delete")
    public String delete(
            @PathVariable Long applicationId,
            @PathVariable Long noteId,
            RedirectAttributes redirectAttributes) {

        try {

            noteService.delete(
                    applicationId,
                    noteId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Note not found",
                    ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "ノートを削除しました。");

        return detailRedirect(applicationId);
    }

    // Return to the notes tab
    private String detailRedirect(Long applicationId) {

        return "redirect:/applications/"
                + applicationId
                + "#notes";
    }
}
