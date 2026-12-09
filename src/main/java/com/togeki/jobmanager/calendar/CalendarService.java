package com.togeki.jobmanager.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.togeki.jobmanager.schedule.Schedule;
import com.togeki.jobmanager.schedule.ScheduleService;
import com.togeki.jobmanager.todo.Todo;
import com.togeki.jobmanager.todo.TodoService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CalendarService {

    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("HH:mm");

    private static final DateTimeFormatter DATE_TIME_FORMAT =
            DateTimeFormatter.ofPattern("MM/dd HH:mm");

    private final ScheduleService scheduleService;
    private final TodoService todoService;

    public CalendarService(
            ScheduleService scheduleService,
            TodoService todoService) {

        this.scheduleService = scheduleService;
        this.todoService = todoService;
    }

    // Retrieve schedules and deadlines for a date range
    @Transactional(readOnly = true)
    public List<CalendarEntry> findEntries(
            LocalDate start,
            LocalDate endExclusive,
            LocalDateTime now) {

        if (start == null ||
                endExclusive == null ||
                now == null ||
                !start.isBefore(endExclusive)) {

            throw new IllegalArgumentException(
                    "Invalid calendar range.");
        }

        LocalDateTime rangeStart =
                start.atStartOfDay();

        LocalDateTime rangeEnd =
                endExclusive.atStartOfDay();

        List<CalendarEntry> entries =
                new ArrayList<>();

        // Convert existing schedules
        for (Schedule schedule :
                scheduleService.findByDateRange(
                        rangeStart, rangeEnd)) {

            entries.add(fromSchedule(schedule));
        }

        // Convert existing task deadlines
        for (Todo todo :
                todoService.findByDateRange(
                        rangeStart, rangeEnd)) {

            entries.add(fromTodo(todo, now));
        }

        // Sort entries by their actual display order
        entries.sort(
                Comparator
                        .comparing(CalendarEntry::sortAt)
                        .thenComparing(
                                CalendarEntry::companyName)
                        .thenComparing(CalendarEntry::title));

        return entries;
    }

    // Convert a schedule into a calendar entry
    private CalendarEntry fromSchedule(
            Schedule schedule) {

        LocalDateTime startAt =
                schedule.getStartAt();

        LocalDateTime sortAt =
                schedule.isDateOnly()
                    ? startAt.toLocalDate()
                            .atTime(LocalTime.MAX)
                    : startAt;

        return new CalendarEntry(

                schedule.getId(),

                schedule.getApplication().getId(),

                schedule.getApplication()
                        .getCompany().getName(),

                schedule.getTitle(),

                schedule.getEventType(),

                startAt,

                sortAt,

                formatScheduleTime(schedule),

                false,

                false,

                schedule.getLocation(),

                schedule.getMeetingUrl()
        );
    }

    // Convert a task deadline into a calendar entry
    public CalendarEntry fromTodo(
            Todo todo,
            LocalDateTime now) {

        String timeLabel = todo.isDueDateOnly()

                ? "当日締切"

                : todo.getDueAt()
                        .format(TIME_FORMAT) + " 締切";

        return new CalendarEntry(

                todo.getId(),

                todo.getApplication().getId(),

                todo.getApplication()
                        .getCompany().getName(),

                todo.getTitle(),

                "DEADLINE",

                todo.getDueAt(),

                TodoService.effectiveDueAt(todo),

                timeLabel,

                todo.isCompleted(),

                TodoService.isOverdue(todo, now),

                null,

                null
        );
    }

    // Format a schedule time range
    private String formatScheduleTime(
            Schedule schedule) {

        if (schedule.isDateOnly()) {

            return "時間未定";
        }

        String start = schedule.getStartAt()
                .format(TIME_FORMAT);

        if (schedule.getEndAt() == null) {

            return start;
        }

        boolean sameDay = schedule.getStartAt()
                .toLocalDate()
                .equals(
                    schedule.getEndAt().toLocalDate());

        String end = schedule.getEndAt().format(
                sameDay ? TIME_FORMAT : DATE_TIME_FORMAT);

        return start + " ～ " + end;
    }
}
