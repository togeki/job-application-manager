package com.togeki.jobmanager.todo;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.util.Comparator;

import com.togeki.jobmanager.user.CurrentUserService;

@Service
public class TodoService {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private final TodoRepository todoRepository;
    private final ApplicationService applicationService;
    private final SelectionStageRepository stageRepository;
    private final CurrentUserService currentUserService;

    public TodoService(
            TodoRepository todoRepository,
            ApplicationService applicationService,
            SelectionStageRepository stageRepository,
            CurrentUserService currentUserService) {

        this.todoRepository = todoRepository;
        this.applicationService = applicationService;
        this.stageRepository = stageRepository;
        this.currentUserService = currentUserService;
    }

    // 1. List tasks belonging to an application
    @Transactional(readOnly = true)
    public List<Todo> findByApplicationId(
            Long applicationId) {

        findApplication(applicationId);

        return todoRepository
                .findByApplication_IdOrderByIdDesc(
                        applicationId);
    }

    // Find tasks within the current user's workspace
    @Transactional(readOnly = true)
    public List<Todo> findAllForWorkspace() {

        Long userId =
                currentUserService.requireUserId();

        return todoRepository
                .findByApplication_UserIdOrderByIdDesc(
                        userId)
                .stream()
                .sorted(
                    Comparator
                        .comparing(Todo::isCompleted)
                        .thenComparing(
                            TodoService::effectiveDueAt,
                            Comparator.nullsLast(
                                Comparator.naturalOrder()))
                        .thenComparing(
                            Todo::getId,
                            Comparator.reverseOrder())
                )
                .toList();
    }

    // Find calendar deadlines owned by the current user
    @Transactional(readOnly = true)
    public List<Todo> findByDateRange(
            LocalDateTime start,
            LocalDateTime end) {

        if (start == null || end == null ||
                !start.isBefore(end)) {

            throw new IllegalArgumentException(
                    "Invalid date range.");
        }

        Long userId =
                currentUserService.requireUserId();

        return todoRepository
                .findByApplication_UserIdAndDueAtGreaterThanEqualAndDueAtLessThanOrderByDueAtAscIdAsc(
                        userId,
                        start,
                        end);
    }

    // Convert a stored deadline to its effective deadline
    public static LocalDateTime effectiveDueAt(Todo todo) {

        if (todo.getDueAt() == null) {
            return null;
        }

        if (todo.isDueDateOnly()) {

            return todo.getDueAt()
                    .toLocalDate()
                    .atTime(LocalTime.MAX);
        }

        return todo.getDueAt();
    }

    // Determine whether an incomplete task is overdue
    public static boolean isOverdue(
            Todo todo,
            LocalDateTime now) {

        LocalDateTime deadline = effectiveDueAt(todo);

        return !todo.isCompleted()
                && deadline != null
                && now.isAfter(deadline);
}

    // 2. Find a task owned by the current user
    @Transactional(readOnly = true)
    public Todo findById(
            Long applicationId,
            Long todoId) {

        // Verify application ownership
        findApplication(applicationId);

        return todoRepository
                .findByIdAndApplication_Id(
                        todoId, applicationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Todo not found: " + todoId));
    }


    // 3. Create a task
    @Transactional
    public Todo create(
            Long applicationId,
            TodoForm form) {

        Application application =
                findApplication(applicationId);

        Todo todo = new Todo();

        todo.setApplication(application);

        applyFields(todo, applicationId, form);

        return todoRepository.save(todo);
    }

    // 4. Update an existing task
    @Transactional
    public Todo update(
            Long applicationId,
            Long todoId,
            TodoForm form) {

        Todo todo = findById(applicationId, todoId);

        applyFields(todo, applicationId, form);

        return todoRepository.save(todo);
    }

    // 5. Update completion status
    @Transactional
    public Todo setCompleted(
            Long applicationId,
            Long todoId,
            boolean completed) {

        Todo todo = findById(applicationId, todoId);

        // Preserve the original completion time
        if (todo.isCompleted() == completed) {
            return todo;
        }

        todo.setCompleted(completed);

        todo.setCompletedAt(
                completed
                    ? LocalDateTime.now(JAPAN_ZONE)
                    : null);

        return todoRepository.save(todo);
    }

    // 6. Delete a task
    @Transactional
    public void delete(
            Long applicationId,
            Long todoId) {

        Todo todo = findById(applicationId, todoId);

        todoRepository.delete(todo);

        todoRepository.flush();
    }

    // Verify that the application belongs to the current user
    private Application findApplication(Long applicationId) {

        if (applicationId == null) {

            throw new IllegalArgumentException(
                    "Application ID is required.");
        }

        return applicationService.findById(applicationId);
    }

    // Verify that a stage belongs to the same application
    private SelectionStage findStage(
            Long applicationId,
            Long selectionStageId) {

        if (selectionStageId == null) {
            return null;
        }

        return stageRepository
                .findByIdAndApplication_Id(
                        selectionStageId, applicationId)
                .orElseThrow(() ->
                        new IllegalArgumentException(
                                "Invalid selection stage."));
    }

    // Validate and apply task information
    private void applyFields(
            Todo todo,
            Long applicationId,
            TodoForm form) {

        String title = form.getTitle();

        if (title == null || title.isBlank()) {

            throw new IllegalArgumentException(
                    "Todo title is required.");
        }

        title = title.trim();

        if (title.length() > 200) {

            throw new IllegalArgumentException(
                    "Todo title is too long.");
        }

        String description = form.getDescription();

        if (description != null) {

            description = description.isBlank()
                    ? null
                    : description.trim();
        }

        if (description != null &&
                description.length() > 10000) {

            throw new IllegalArgumentException(
                    "Todo description is too long.");
        }

        if (!form.isDueInputValid()) {

            throw new IllegalArgumentException(
                    "Invalid due date or time.");
        }

        SelectionStage stage = findStage(
                applicationId,
                form.getSelectionStageId());

        todo.setTitle(title);
        todo.setDescription(description);
        todo.setSelectionStage(stage);
        todo.setDueAt(form.toDueAt());
        todo.setDueDateOnly(form.isDueDateOnly());
    }
}
