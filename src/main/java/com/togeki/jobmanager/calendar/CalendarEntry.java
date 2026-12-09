package com.togeki.jobmanager.calendar;

import java.time.LocalDate;
import java.time.LocalDateTime;

// Unified read-only calendar entry
public record CalendarEntry(

        Long sourceId,
        Long applicationId,
        String companyName,
        String title,
        String type,
        LocalDateTime dateTime,
        LocalDateTime sortAt,
        String timeLabel,
        boolean completed,
        boolean overdue,
        String location,
        String meetingUrl

) {

    // Calendar date
    public LocalDate date() {

        return dateTime.toLocalDate();
    }

    // Display label for each calendar entry type
    public String typeLabel() {

        return switch (type) {

            case "INTERVIEW" -> "面接";

            case "EXAM" -> "試験";

            case "BRIEFING" -> "説明会";

            case "DEADLINE" -> "締切";

            default -> "その他";
        };
    }
}
