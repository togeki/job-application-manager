package com.togeki.jobmanager.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

@Controller
@RequestMapping("/calendar")
public class CalendarController {

    private static final ZoneId JAPAN_ZONE =
            ZoneId.of("Asia/Tokyo");

    private final CalendarService calendarService;

    public CalendarController(
            CalendarService calendarService) {

        this.calendarService = calendarService;
    }

    // Display the monthly calendar
    @GetMapping
    public String index(

            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
            LocalDate date,

            Model model) {

        LocalDateTime now =
                LocalDateTime.now(JAPAN_ZONE);

        LocalDate today =
                now.toLocalDate();

        // Use today when no date is selected
        LocalDate selectedDate =
                date == null ? today : date;

        if (selectedDate.getYear() < 1900 ||
                selectedDate.getYear() > 2100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Unsupported calendar year.");
        }

        YearMonth month =
                YearMonth.from(selectedDate);

        LocalDate monthStart =
                month.atDay(1);

        LocalDate monthEnd =
                month.plusMonths(1).atDay(1);

        // Start the calendar grid on Sunday
        int offset =
                monthStart.getDayOfWeek().getValue() % 7;

        LocalDate gridStart =
                monthStart.minusDays(offset);

        List<LocalDate> days =
                new ArrayList<>();

        Map<LocalDate, List<CalendarEntry>> entriesByDate =
                new LinkedHashMap<>();

        // Create a stable six-week calendar grid
        for (int i = 0; i < 42; i++) {

            LocalDate day =
                    gridStart.plusDays(i);

            days.add(day);

            entriesByDate.put(
                    day, new ArrayList<>());
        }

        // Retrieve existing calendar entries
        List<CalendarEntry> entries =
                calendarService.findEntries(
                        monthStart, monthEnd, now);

        // Group entries by calendar date
        for (CalendarEntry entry : entries) {

            entriesByDate.get(entry.date())
                    .add(entry);
        }

        String monthLabel =
                month.getYear() + "年"
                + month.getMonthValue() + "月";

        LocalDate previousDate =
                month.equals(YearMonth.of(1900, 1))
                    ? null
                    : month.minusMonths(1).atDay(1);

        LocalDate nextDate =
                month.equals(YearMonth.of(2100, 12))
                    ? null
                    : month.plusMonths(1).atDay(1);

        model.addAttribute("today", today);

        model.addAttribute(
                "selectedDate", selectedDate);

        model.addAttribute("monthStart", monthStart);
        model.addAttribute("monthEnd", monthEnd);

        model.addAttribute("monthLabel", monthLabel);

        model.addAttribute(
                "previousDate", previousDate);

        model.addAttribute("nextDate", nextDate);

        model.addAttribute("days", days);

        model.addAttribute(
                "entriesByDate", entriesByDate);

        model.addAttribute(
                "selectedEntries",
                entriesByDate.get(selectedDate));

        return "calendar/index";
    }
}
