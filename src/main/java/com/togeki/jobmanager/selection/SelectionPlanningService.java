package com.togeki.jobmanager.selection;

import java.time.LocalDateTime;
import java.util.Locale;

import com.togeki.jobmanager.schedule.ScheduleService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import java.util.Objects;

import com.togeki.jobmanager.schedule.Schedule;

import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoForm;
import com.togeki.jobmanager.todo.TodoService;

@Service
public class SelectionPlanningService {

    private final SelectionStageService stageService;
    private final ScheduleService scheduleService;
    private final TodoService todoService;

    public SelectionPlanningService(
            SelectionStageService stageService,
            ScheduleService scheduleService,
            TodoService todoService) {

        this.stageService = stageService;
        this.scheduleService = scheduleService;
        this.todoService = todoService;
    }

    // Create a stage and automatically create its schedule
    @Transactional
    public SelectionStage create(
            Long applicationId,
            SelectionPlanningForm form,
            Long beforeStageId) {

        // Validate schedule information
        if (!form.isScheduleDateValid() ||
                !form.isScheduleTimeValid()) {

            throw new IllegalArgumentException(
                    "Invalid schedule information.");
        }

        int sortOrder =
                calculateNextSortOrder(applicationId);

        // Create the selection stage
        SelectionStage stage = stageService.create(
                applicationId,
                form.getStageName(),
                sortOrder,
                form.getStatus(),
                form.getResultAt(),
                form.getRemarks());

        // Insert the new stage at the requested position
        if (beforeStageId != null) {

            stageService.insertBefore(
                    applicationId,
                    stage.getId(),
                    beforeStageId);
        }

        // Register the deadline in the same transaction
        if (form.getDeadlineTodoId() != null) {

            throw new IllegalArgumentException(
                    "Invalid deadline task.");
        }

        saveDeadline(applicationId, stage, form);

        // No event date means no schedule
        if (!form.hasSchedule()) {
            return stage;
        }

        // Automatically determine the event type
        String eventType = resolveEventType(
                stage.getStageName(),
                form.getEventType());

        // Create and link the schedule
        scheduleService.create(
                applicationId,
                stage.getId(),
                stage.getStageName(),
                eventType,
                toStartAt(form),
                toEndAt(form),
                form.isDateOnly(),
                form.getMeetingUrl(),
                form.getLocation());

        return stage;
    }
        
    // Update a stage and its selected schedule atomically
    @Transactional
    public void update(
            Long applicationId,
            Long stageId,
            Long scheduleId,
            SelectionPlanningForm form) {

        // Validate schedule information
        if (!form.isScheduleDateValid() ||
                !form.isScheduleTimeValid()) {

            throw new IllegalArgumentException(
                    "Invalid schedule information.");
        }

        // Verify stage ownership
        SelectionStage stage =
                stageService.findById(applicationId, stageId);

        String originalStageName = stage.getStageName();

        Schedule existingSchedule = null;

        // Verify the selected schedule belongs to this stage
        if (scheduleId != null) {

            existingSchedule =
                    scheduleService.findById(
                            applicationId, scheduleId);

            if (existingSchedule.getSelectionStage() == null ||
                    !Objects.equals(
                            existingSchedule.getSelectionStage().getId(),
                            stageId)) {

                throw new NoSuchElementException(
                        "Schedule does not belong to this stage.");
            }

            // Do not silently delete an existing schedule
            if (!form.hasSchedule()) {

                throw new IllegalArgumentException(
                        "Existing schedule requires an event date.");
            }

        } else if (form.hasSchedule()) {

            // Prevent accidental duplicate schedule creation
            boolean alreadyHasSchedule = scheduleService
                    .findByApplicationId(applicationId)
                    .stream()
                    .anyMatch(schedule ->
                            schedule.getSelectionStage() != null &&
                            Objects.equals(
                                schedule.getSelectionStage().getId(),
                                stageId));

            if (alreadyHasSchedule) {

                throw new IllegalArgumentException(
                        "Select an existing schedule to update.");
            }
        }

        // Update the selection stage without changing its order
        SelectionStage updatedStage = stageService.update(
                applicationId,
                stageId,
                form.getStageName(),
                stage.getSortOrder(),
                form.getStatus(),
                form.getResultAt(),
                form.getRemarks());

        // Create or update the linked deadline
        saveDeadline(applicationId, updatedStage, form);

        // Stage-only update
        if (!form.hasSchedule()) {
            return;
        }

        String eventType = resolveEventType(
                updatedStage.getStageName(),
                form.getEventType());

        if (existingSchedule == null) {

            // Create a schedule when the date becomes available
            scheduleService.create(
                    applicationId,
                    stageId,
                    updatedStage.getStageName(),
                    eventType,
                    toStartAt(form),
                    toEndAt(form),
                    form.isDateOnly(),
                    form.getMeetingUrl(),
                    form.getLocation());

        } else {

            // Preserve a custom schedule title
            String title = Objects.equals(
                    existingSchedule.getTitle(),
                    originalStageName)
                    ? updatedStage.getStageName()
                    : existingSchedule.getTitle();

            // Update the existing schedule
            scheduleService.update(
                    applicationId,
                    existingSchedule.getId(),
                    stageId,
                    title,
                    eventType,
                    toStartAt(form),
                    toEndAt(form),
                    form.isDateOnly(),
                    form.getMeetingUrl(),
                    form.getLocation());
        }
    }

    // Create or update a deadline linked to the selection stage
    private void saveDeadline(
            Long applicationId,
            SelectionStage stage,
            SelectionPlanningForm form) {

        if (!form.isDeadlineInputValid()) {

            throw new IllegalArgumentException(
                    "Invalid deadline information.");
        }

        // No deadline was supplied
        if (!form.hasDeadline()) {
            return;
        }

        Long todoId = form.getDeadlineTodoId();

        Todo existingTodo = null;

        if (todoId != null) {

            // Verify ownership of the selected task
            existingTodo = todoService.findById(
                    applicationId, todoId);

            if (existingTodo.getSelectionStage() == null
                    || !Objects.equals(
                            existingTodo.getSelectionStage().getId(),
                            stage.getId())
                    || existingTodo.isCompleted()
                    || existingTodo.getDueAt() == null) {

                throw new IllegalArgumentException(
                        "Invalid deadline task.");
            }

        } else {

            // Prevent accidental duplicate deadline creation
            boolean hasOpenDeadline = todoService
                    .findByApplicationId(applicationId)
                    .stream()
                    .anyMatch(todo ->
                            !todo.isCompleted()
                            && todo.getDueAt() != null
                            && todo.getSelectionStage() != null
                            && Objects.equals(
                                todo.getSelectionStage().getId(),
                                stage.getId()));

            if (hasOpenDeadline) {

                throw new IllegalArgumentException(
                        "Select an existing deadline to update.");
            }
        }

        // Use the stage name when no custom title is supplied
        String deadlineTitle = form.getDeadlineTitle();

        if (deadlineTitle == null || deadlineTitle.isBlank()) {

            deadlineTitle = stage.getStageName();
        }

        // Reuse the existing task form and business logic
        TodoForm todoForm = new TodoForm();

        todoForm.setTitle(deadlineTitle);
        todoForm.setSelectionStageId(stage.getId());
        todoForm.setDueDate(form.getDeadlineDate());
        todoForm.setDueTime(form.getDeadlineTime());

        if (existingTodo == null) {

            todoService.create(applicationId, todoForm);

        } else {

            // Preserve the original task description
            todoForm.setDescription(
                    existingTodo.getDescription());

            todoService.update(
                    applicationId,
                    existingTodo.getId(),
                    todoForm);
        }
    }

    // Determine the event type from the stage name
    private String resolveEventType(
            String stageName,
            String requestedType) {

        // Respect the user's explicit selection
        if (requestedType != null &&
                !requestedType.isBlank() &&
                !"AUTO".equals(requestedType)) {

            return requestedType;
        }

        String name = stageName
                .toUpperCase(Locale.ROOT);

        // Company briefings
        if (name.contains("説明会") ||
                name.contains("セミナー") ||
                name.contains("BRIEFING")) {

            return "BRIEFING";
        }

        // Interviews
        if (name.contains("面接") ||
                name.contains("面談") ||
                name.contains("INTERVIEW")) {

            return "INTERVIEW";
        }

        // Aptitude tests and examinations
        if (name.contains("SPI") ||
                name.contains("CAB") ||
                name.contains("GAB") ||
                name.contains("適性") ||
                name.contains("試験") ||
                name.contains("筆記") ||
                name.contains("テスト") ||
                name.contains("EXAM") ||
                name.contains("TEST")) {

            return "EXAM";
        }

        return "OTHER";
    }

    // Calculate the next display order
    private int calculateNextSortOrder(Long applicationId) {

        int maxSortOrder = stageService
                .findByApplicationId(applicationId)
                .stream()
                .mapToInt(SelectionStage::getSortOrder)
                .max()
                .orElse(0);

        if (maxSortOrder > Integer.MAX_VALUE - 10) {

            throw new IllegalArgumentException(
                    "Sort order limit exceeded.");
        }

        return maxSortOrder + 10;
    }

    // Convert the date and optional start time
    private LocalDateTime toStartAt(
            SelectionPlanningForm form) {

        if (form.isDateOnly()) {

            return form.getEventDate()
                    .atStartOfDay();
        }

        return form.getEventDate()
                .atTime(form.getStartTime());
    }

    // Convert the optional end time
    private LocalDateTime toEndAt(
            SelectionPlanningForm form) {

        if (form.isDateOnly() ||
                form.getEndTime() == null) {

            return null;
        }

        return form.getEventDate()
                .atTime(form.getEndTime());
    }
}
