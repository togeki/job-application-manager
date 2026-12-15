package com.togeki.jobmanager.note;

import java.time.LocalDateTime;
import java.util.List;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.user.CurrentUserService;

import jakarta.validation.Validator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NoteService {

    private final NoteRepository noteRepository;
    private final ApplicationService applicationService;
    private final CurrentUserService currentUserService;
    private final Validator validator;

    public NoteService(
            NoteRepository noteRepository,
            ApplicationService applicationService,
            CurrentUserService currentUserService,
            Validator validator) {

        this.noteRepository = noteRepository;
        this.applicationService = applicationService;
        this.currentUserService = currentUserService;
        this.validator = validator;
    }

    // Detached private note view
    public record NoteView(
            Long id,
            String title,
            String content,
            LocalDateTime createdAt,
            LocalDateTime updatedAt) {
    }

    // 1. Load notes in descending update order
    @Transactional(readOnly = true)
    public List<NoteView> findByApplicationId(
            Long applicationId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        return noteRepository
                .findByApplication_UserIdAndApplication_IdOrderByUpdatedAtDescIdDesc(
                        userId,
                        applicationId)
                .stream()
                .map(this::toView)
                .toList();
    }

    // 2. Read a single owned note
    @Transactional(readOnly = true)
    public NoteView findById(
            Long applicationId,
            Long noteId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        Note note = noteRepository
                .findByIdAndApplication_UserIdAndApplication_Id(
                        noteId,
                        userId,
                        applicationId)
                .orElseThrow(this::noteNotFound);

        return toView(note);
    }

    // 3. Create a note
    @Transactional
    public Long create(
            Long applicationId,
            NoteForm form) {

        currentUserService.requireUserId();

        Application application =
                applicationService.findById(applicationId);

        validateForm(form);

        Note note = new Note(application);

        applyFields(note, form);

        return noteRepository
                .saveAndFlush(note)
                .getId();
    }

    // 4. Update a note
    @Transactional
    public void update(
            Long applicationId,
            Long noteId,
            NoteForm form) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        Note note = findOwnedForUpdate(
                applicationId,
                noteId,
                userId);

        validateForm(form);

        applyFields(note, form);

        noteRepository.saveAndFlush(note);
    }

    // 5. Delete a note
    @Transactional
    public void delete(
            Long applicationId,
            Long noteId) {

        Long userId =
                currentUserService.requireUserId();

        applicationService.findById(applicationId);

        Note note = findOwnedForUpdate(
                applicationId,
                noteId,
                userId);

        // The existing database foreign key preserves
        // attachments by setting their note_id to NULL
        noteRepository.delete(note);

        noteRepository.flush();
    }

    private Note findOwnedForUpdate(
            Long applicationId,
            Long noteId,
            Long userId) {

        return noteRepository.findOwnedForUpdate(
                noteId,
                applicationId,
                userId)
                .orElseThrow(this::noteNotFound);
    }

    private void validateForm(NoteForm form) {

        if (form == null) {

            throw new IllegalArgumentException(
                    "ノートを入力してください。");
        }

        var violations = validator.validate(form);

        if (!violations.isEmpty()) {

            throw new IllegalArgumentException(
                    violations.iterator()
                            .next()
                            .getMessage());
        }

        if (form.getTitle().isBlank()) {

            throw new IllegalArgumentException(
                    "タイトルを入力してください。");
        }
    }

    private void applyFields(
            Note note,
            NoteForm form) {

        note.setTitle(form.getTitle().strip());

        String content = form.getContent();

        // Preserve formatting and line breaks in note content
        note.setContent(
                content == null || content.isBlank()
                    ? null
                    : content);
    }

    private NoteView toView(Note note) {

        return new NoteView(
                note.getId(),
                note.getTitle(),
                note.getContent(),
                note.getCreatedAt(),
                note.getUpdatedAt());
    }

    private NoSuchElementException noteNotFound() {

        return new NoSuchElementException(
                "Note not found.");
    }
}
