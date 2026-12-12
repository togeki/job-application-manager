package com.togeki.jobmanager.application;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.togeki.jobmanager.schedule.Schedule;
import com.togeki.jobmanager.schedule.ScheduleRepository;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;
import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoRepository;
import com.togeki.jobmanager.todo.TodoService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.NoSuchElementException;
import com.togeki.jobmanager.user.CurrentUserService;
@Service
public class ApplicationOverviewService {

    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd");

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm");

    private static final Set<String> CLOSED_STAGE_STATUSES =
            Set.of("PASSED", "FAILED", "SKIPPED");

    private static final Comparator<Todo> DEADLINE_ORDER =
            Comparator
                    .comparing(
                            TodoService::effectiveDueAt,
                            Comparator.nullsLast(
                                    Comparator.naturalOrder()))
                    .thenComparing(Todo::getId);

    private final ScheduleRepository scheduleRepository;
    private final SelectionStageRepository stageRepository;
    private final TodoRepository todoRepository;
    private final CurrentUserService currentUserService;

    public ApplicationOverviewService(
            ScheduleRepository scheduleRepository,
            SelectionStageRepository stageRepository,
            TodoRepository todoRepository,
            CurrentUserService currentUserService) {

        this.scheduleRepository = scheduleRepository;
        this.stageRepository = stageRepository;
        this.todoRepository = todoRepository;
        this.currentUserService = currentUserService;
    }

    // Calculate next actions within the current user's workspace
    @Transactional(readOnly = true)
    public Map<Long, NextAction> findNextActions(
            List<Application> applications,
            LocalDateTime now) {

        Long userId =
                currentUserService.requireUserId();

        Map<Long, NextAction> result =
                new LinkedHashMap<>();

        if (applications.isEmpty()) {
            return result;
        }

        // Reject applications outside the current user's workspace
        if (applications.stream()
                .anyMatch(application ->
                    !userId.equals(application.getUserId()))) {

            throw new NoSuchElementException(
                    "Application not found.");
        }

        List<Long> applicationIds =
                applications.stream()
                        .map(Application::getId)
                        .toList();

        // Load owned schedules in a single batch
        Map<Long, List<Schedule>> schedulesByApplication =
                scheduleRepository
                    .findByApplication_UserIdAndApplication_IdInOrderByStartAtAscIdAsc(
                            userId,
                            applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                            schedule ->
                                schedule.getApplication().getId()));

        // Load owned selection stages in a single batch
        Map<Long, List<SelectionStage>> stagesByApplication =
                stageRepository
                    .findByApplication_UserIdAndApplication_IdInOrderBySortOrderAscIdAsc(
                            userId,
                            applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                            stage ->
                                stage.getApplication().getId()));

        // Load owned tasks in a single batch
        Map<Long, List<Todo>> todosByApplication =
                todoRepository
                    .findByApplication_UserIdAndApplication_IdInOrderByIdDesc(
                            userId,
                            applicationIds)
                    .stream()
                    .collect(Collectors.groupingBy(
                            todo ->
                                todo.getApplication().getId()));

        // Calculate one summary per application
        for (Application application : applications) {

            Long id = application.getId();

            NextAction action = resolveNextAction(

                    application,

                    schedulesByApplication
                            .getOrDefault(id, List.of()),

                    stagesByApplication
                            .getOrDefault(id, List.of()),

                    todosByApplication
                            .getOrDefault(id, List.of()),

                    now
            );

            result.put(id, action);
        }

        return result;
    }

    // Determine the most relevant next action
    private NextAction resolveNextAction(
            Application application,
            List<Schedule> schedules,
            List<SelectionStage> stages,
            List<Todo> todos,
            LocalDateTime now) {

        // Closed applications do not require a next action
        if ("REJECTED".equals(application.getStatus()) ||
                "WITHDRAWN".equals(application.getStatus())) {

            return new NextAction(
                    "選考終了", "", "CLOSED");
        }

        // Ignore completed tasks
        List<Todo> openTodos =
                todos.stream()
                        .filter(todo -> !todo.isCompleted())
                        .sorted(DEADLINE_ORDER)
                        .toList();

        // Priority 1: overdue tasks
        Todo overdueTodo = openTodos.stream()
                .filter(todo ->
                        TodoService.isOverdue(todo, now))
                .findFirst()
                .orElse(null);

        if (overdueTodo != null) {

            return new NextAction(
                    overdueTodo.getTitle(),
                    formatDeadline(overdueTodo)
                            + "・期限超過",
                    "OVERDUE");
        }

        // Priority 2: nearest scheduled event or deadline
        Schedule nextSchedule = schedules.stream()
                .filter(schedule ->
                        isRelevantSchedule(schedule, now))
                .min(
                    Comparator
                        .comparing(
                            ApplicationOverviewService::scheduleSortAt)
                        .thenComparing(Schedule::getId))
                .orElse(null);

        Todo nextDeadline = openTodos.stream()
                .filter(todo -> todo.getDueAt() != null)
                .findFirst()
                .orElse(null);

        if (nextDeadline != null &&
                (nextSchedule == null ||
                    !TodoService.effectiveDueAt(nextDeadline)
                        .isAfter(scheduleSortAt(nextSchedule)))) {

            return new NextAction(
                    nextDeadline.getTitle(),
                    formatDeadline(nextDeadline),
                    "DEADLINE");
        }

        if (nextSchedule != null) {

            return new NextAction(
                    nextSchedule.getTitle(),
                    formatSchedule(nextSchedule),
                    "SCHEDULE");
        }

        // Priority 3: an incomplete task without a deadline
        if (!openTodos.isEmpty()) {

            return new NextAction(
                    openTodos.get(0).getTitle(),
                    "締切なし",
                    "TASK");
        }

        // Priority 4: active stages or pending results
        for (SelectionStage stage : stages) {

            if ("WAITING_RESULT".equals(stage.getStatus())) {

                return new NextAction(
                        stage.getStageName(),
                        "結果待ち",
                        "WAITING");
            }

            if ("IN_PROGRESS".equals(stage.getStatus())) {

                return new NextAction(
                        stage.getStageName(),
                        "進行中",
                        "STAGE");
            }
        }

        // Priority 5: the first pending selection stage
        for (SelectionStage stage : stages) {

            if ("PENDING".equals(stage.getStatus())) {

                return new NextAction(
                        stage.getStageName(),
                        "未実施・予定を確認",
                        "STAGE");
            }
        }

        // Priority 6: no known upcoming activity
        return new NextAction(
                "次の予定なし",
                "",
                "NONE");
    }

    // Check whether a schedule is still relevant
    private boolean isRelevantSchedule(
            Schedule schedule,
            LocalDateTime now) {

        SelectionStage stage =
                schedule.getSelectionStage();

        if (stage != null &&
                CLOSED_STAGE_STATUSES.contains(
                        stage.getStatus())) {

            return false;
        }

        if (schedule.isDateOnly()) {

            return !schedule.getStartAt()
                    .toLocalDate()
                    .isBefore(now.toLocalDate());
        }

        // Include an event that has not started yet
        if (!schedule.getStartAt().isBefore(now)) {
            return true;
        }

        // Include an event that is currently in progress
        return schedule.getEndAt() != null
                && schedule.getEndAt().isAfter(now);
    }

    // Place date-only schedules after timed events
    private static LocalDateTime scheduleSortAt(
            Schedule schedule) {

        return schedule.isDateOnly()

                ? schedule.getStartAt()
                        .toLocalDate()
                        .atTime(LocalTime.MAX)

                : schedule.getStartAt();
    }

    // Format a task deadline
    private String formatDeadline(Todo todo) {

        return todo.getDueAt().format(

                todo.isDueDateOnly()

                    ? DATE_FORMAT

                    : DATE_TIME_FORMAT

        ) + " 締切";
    }

    // Format a scheduled event
    private String formatSchedule(Schedule schedule) {

        if (schedule.isDateOnly()) {

            return schedule.getStartAt()
                    .format(DATE_FORMAT)
                    + "・時間未定";
        }

        return schedule.getStartAt()
                .format(DATE_TIME_FORMAT);
    }
}
