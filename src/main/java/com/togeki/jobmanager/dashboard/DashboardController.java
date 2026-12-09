package com.togeki.jobmanager.dashboard;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.calendar.CalendarEntry;
import com.togeki.jobmanager.calendar.CalendarService;
import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoService;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class DashboardController {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern(
                    "yyyy年M月d日（E）", Locale.JAPANESE);

    private final ApplicationService applicationService;
    private final CalendarService calendarService;
    private final TodoService todoService;

    public DashboardController(
            ApplicationService applicationService,
            CalendarService calendarService,
            TodoService todoService) {

        this.applicationService = applicationService;
        this.calendarService = calendarService;
        this.todoService = todoService;
    }

    // Redirect the application root to the dashboard
    @GetMapping("/")
    public String home() {

        return "redirect:/dashboard";
    }

    // Display the dashboard
    @GetMapping("/dashboard")
    public String index(Model model) {

        LocalDateTime now =
                LocalDateTime.now(JAPAN_ZONE);

        LocalDate today = now.toLocalDate();

        List<Application> applications =
                applicationService.findAll();

        List<Todo> todos =
                todoService.findAllForWorkspace();

        // Prepare application status labels
        Map<String, String> statusLabels =
                createStatusLabels();

        Map<String, Long> statusCounts =
                new LinkedHashMap<>();

        // Initialize every status, including empty groups
        for (String status : statusLabels.keySet()) {

            statusCounts.put(status, 0L);
        }

        // Count application records by status
        for (Application application : applications) {

            statusCounts.computeIfPresent(
                    application.getStatus(),
                    (key, count) -> count + 1);
        }

        // Convert overdue tasks into unified entries
        List<CalendarEntry> overdueEntries =
                todos.stream()
                        .filter(todo ->
                            TodoService.isOverdue(todo, now))
                        .map(todo ->
                            calendarService.fromTodo(todo, now))
                        .toList();

        // Retrieve today and the next seven calendar days
        List<CalendarEntry> entries =
                calendarService.findEntries(
                        today,
                        today.plusDays(8),
                        now);

        // Exclude completed tasks and overdue tasks
        List<CalendarEntry> todayEntries =
                entries.stream()
                        .filter(entry ->
                            entry.date().equals(today))
                        .filter(entry -> !entry.completed())
                        .filter(entry -> !entry.overdue())
                        .toList();

        // Show tomorrow through seven days from today
        List<CalendarEntry> upcomingEntries =
                entries.stream()
                        .filter(entry ->
                            entry.date().isAfter(today))
                        .filter(entry -> !entry.completed())
                        .toList();

        // Build agenda groups in priority order
        Map<String, List<CalendarEntry>> agendaGroups =
                new LinkedHashMap<>();

        agendaGroups.put(
                "overdue", overdueEntries);

        agendaGroups.put(
                "today", todayEntries);

        agendaGroups.put(
                "upcoming", upcomingEntries);

        // Count incomplete tasks
        long openTodoCount =
                todos.stream()
                        .filter(todo -> !todo.isCompleted())
                        .count();

        // Dashboard summary
        model.addAttribute(
                "todayLabel", today.format(DATE_FORMAT));

        model.addAttribute(
                "totalApplications", applications.size());

        model.addAttribute(
                "statusLabels", statusLabels);

        model.addAttribute(
                "statusCounts", statusCounts);

        model.addAttribute(
                "openTodoCount", openTodoCount);

        model.addAttribute(
                "overdueCount", overdueEntries.size());

        model.addAttribute(
                "agendaGroups", agendaGroups);

        return "dashboard/index";
    }

    // Complete a task directly from the dashboard
    @PostMapping(
        "/dashboard/tasks/{applicationId}/{todoId}/complete")
    public String completeTask(

            @PathVariable Long applicationId,
            @PathVariable Long todoId,
            RedirectAttributes redirectAttributes) {

        try {

            todoService.setCompleted(
                    applicationId,
                    todoId,
                    true);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Todo not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "タスクを完了しました。");

        return "redirect:/dashboard";
    }

    // Application status display labels
    private Map<String, String> createStatusLabels() {

        Map<String, String> labels =
                new LinkedHashMap<>();

        labels.put("CONSIDERING", "検討中");
        labels.put("APPLIED", "応募済み");
        labels.put("SCREENING", "選考中");
        labels.put("OFFER", "内定");
        labels.put("REJECTED", "不合格");
        labels.put("WITHDRAWN", "辞退");

        return labels;
    }
}
