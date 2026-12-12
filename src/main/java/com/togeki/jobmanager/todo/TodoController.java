package com.togeki.jobmanager.todo;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;

import jakarta.validation.Valid;
import org.springframework.validation.BindingResult;

import com.togeki.jobmanager.user.CurrentUserService;

@Controller
@RequestMapping("/tasks")
public class TodoController {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private static final Set<String> VALID_FILTERS =
            Set.of("open", "overdue", "done", "all");

    private final TodoService todoService;
    private final ApplicationService applicationService;
    private final SelectionStageRepository stageRepository;
    private final CurrentUserService currentUserService;

    public TodoController(
            TodoService todoService,
            ApplicationService applicationService,
            SelectionStageRepository stageRepository,
            CurrentUserService currentUserService) {

        this.todoService = todoService;
        this.applicationService = applicationService;
        this.stageRepository = stageRepository;
        this.currentUserService = currentUserService;
    }

    // Display tasks across all applications
    @GetMapping
    public String list(
            @RequestParam(defaultValue = "open")
            String filter,
            Model model) {

        String currentFilter = normalizeFilter(filter);

        LocalDateTime now =
                LocalDateTime.now(JAPAN_ZONE);

        List<Todo> allTasks =
                todoService.findAllForWorkspace();

        // Identify overdue tasks
        Set<Long> overdueIds = allTasks.stream()
                .filter(todo ->
                        TodoService.isOverdue(todo, now))
                .map(Todo::getId)
                .collect(Collectors.toSet());

        // Identify tasks due today that are not overdue
        Set<Long> todayIds = allTasks.stream()
                .filter(todo -> !todo.isCompleted())
                .filter(todo -> todo.getDueAt() != null)
                .filter(todo -> !overdueIds.contains(
                        todo.getId()))
                .filter(todo -> todo.getDueAt()
                        .toLocalDate()
                        .equals(now.toLocalDate()))
                .map(Todo::getId)
                .collect(Collectors.toSet());

        // Calculate task counts
        long openCount = allTasks.stream()
                .filter(todo -> !todo.isCompleted())
                .count();

        long doneCount = allTasks.stream()
                .filter(Todo::isCompleted)
                .count();

        Map<String, Long> counts = Map.of(
                "open", openCount,
                "overdue", (long) overdueIds.size(),
                "done", doneCount,
                "all", (long) allTasks.size()
        );

        // Filter tasks for display
        List<Todo> visibleTasks = allTasks.stream()
                .filter(todo -> switch (currentFilter) {

                    case "open" -> !todo.isCompleted();

                    case "overdue" ->
                            overdueIds.contains(todo.getId());

                    case "done" -> todo.isCompleted();

                    default -> true;
                })
                .toList();

        // Filter labels
        Map<String, String> filterOptions =
                new LinkedHashMap<>();

        filterOptions.put("open", "未完了");
        filterOptions.put("overdue", "期限超過");
        filterOptions.put("done", "完了");
        filterOptions.put("all", "すべて");

        model.addAttribute("tasks", visibleTasks);
        model.addAttribute("filter", currentFilter);
        model.addAttribute("filterOptions", filterOptions);
        model.addAttribute("counts", counts);
        model.addAttribute("overdueIds", overdueIds);
        model.addAttribute("todayIds", todayIds);

        // Load applications for the task form
        List<Application> applications =
                applicationService.findAll();

        List<Long> applicationIds =
                applications.stream()
                        .map(Application::getId)
                        .toList();

        // Load selection stages within the current user's workspace
        List<SelectionStage> stages =
                applicationIds.isEmpty()
                    ? List.of()
                    : stageRepository
                        .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                                currentUserService.requireUserId(),
                                applicationIds);

        model.addAttribute(
                "workspaceApplications", applications);

        model.addAttribute(
                "workspaceStages", stages);

        // Preserve submitted values after validation errors
        if (!model.containsAttribute("workspaceTodoForm")) {

            model.addAttribute(
                    "workspaceTodoForm",
                    new WorkspaceTodoForm());
        }

        return "todos/list";
    }

    // Update a task directly from the global task list
    @PostMapping("/{applicationId}/{todoId}/completion")
    public String updateCompletion(
            @PathVariable Long applicationId,
            @PathVariable Long todoId,
            @RequestParam boolean completed,
            @RequestParam(defaultValue = "open")
            String filter,
            RedirectAttributes redirectAttributes) {

        try {

            todoService.setCompleted(
                    applicationId,
                    todoId,
                    completed);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Todo not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                completed
                    ? "タスクを完了しました。"
                    : "タスクを未完了に戻しました。");

        // Keep the current filter after updating a task
        redirectAttributes.addAttribute(
                "filter", normalizeFilter(filter));

        return "redirect:/tasks";
    }

    // Create or update a task from the global workspace
    @PostMapping("/save")
    public String save(

            @Valid @ModelAttribute("workspaceTodoForm")
            WorkspaceTodoForm form,

            BindingResult result,

            @RequestParam(defaultValue = "open")
            String filter,

            Model model,

            RedirectAttributes redirectAttributes) {

        String currentFilter = normalizeFilter(filter);

        boolean editing = form.getTodoId() != null;

        if (!result.hasErrors()) {

            try {

                if (editing) {

                    todoService.update(
                            form.getApplicationId(),
                            form.getTodoId(),
                            form);

                } else {

                    todoService.create(
                            form.getApplicationId(),
                            form);
                }

            } catch (NoSuchElementException ex) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Todo or application not found",
                        ex);

            } catch (IllegalArgumentException ex) {

                if ("Invalid selection stage."
                        .equals(ex.getMessage())) {

                    result.rejectValue(
                            "selectionStageId",
                            "invalid",
                            "関連する選考ステップを確認してください。");

                } else {

                    result.reject(
                            "invalid",
                            "タスクの入力内容を確認してください。");
                }
            }
        }

        // Reopen the dialog when validation fails
        if (result.hasErrors()) {

            model.addAttribute(
                    "workspaceTodoDialogOpen", true);

            return list(currentFilter, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                editing
                    ? "タスクを更新しました。"
                    : "タスクを登録しました。");

        // Newly created tasks are always incomplete
        redirectAttributes.addAttribute(
                "filter",
                editing ? currentFilter : "open");

        return "redirect:/tasks";
    }

    // Delete a task from the global workspace
    @PostMapping("/{applicationId}/{todoId}/delete")
    public String delete(

            @PathVariable Long applicationId,

            @PathVariable Long todoId,

            @RequestParam(defaultValue = "open")
            String filter,

            RedirectAttributes redirectAttributes) {

        try {

            todoService.delete(
                    applicationId, todoId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Todo not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "タスクを削除しました。");

        redirectAttributes.addAttribute(
                "filter", normalizeFilter(filter));

        return "redirect:/tasks";
    }

    // Use a valid filter or fall back to incomplete tasks
    private String normalizeFilter(String filter) {

        return VALID_FILTERS.contains(filter)
                ? filter
                : "open";
    }
}
