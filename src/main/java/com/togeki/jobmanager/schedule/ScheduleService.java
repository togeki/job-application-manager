package com.togeki.jobmanager.schedule;

import java.net.URI;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Set;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.togeki.jobmanager.user.CurrentUserService;

@Service
public class ScheduleService {

    private static final Set<String> VALID_EVENT_TYPES =
            Set.of(
                    "INTERVIEW",
                    "EXAM",
                    "BRIEFING",
                    "OTHER"
            );

    private final ScheduleRepository scheduleRepository;
    private final ApplicationService applicationService;
    private final SelectionStageRepository stageRepository;
    private final CurrentUserService currentUserService;

    public ScheduleService(
            ScheduleRepository scheduleRepository,
            ApplicationService applicationService,
            SelectionStageRepository stageRepository,
            CurrentUserService currentUserService) {

        this.scheduleRepository = scheduleRepository;
        this.applicationService = applicationService;
        this.stageRepository = stageRepository;
        this.currentUserService = currentUserService;
    }

    // 1. List schedules for an application
    @Transactional(readOnly = true)
    public List<Schedule> findByApplicationId(
            Long applicationId) {

        findApplication(applicationId);

        return scheduleRepository
                .findByApplication_IdOrderByStartAtAscIdAsc(
                        applicationId);
    }

    // 2. Find a schedule owned by the current user
    @Transactional(readOnly = true)
    public Schedule findById(
            Long applicationId,
            Long scheduleId) {

        // Verify application ownership
        findApplication(applicationId);

        return scheduleRepository
                .findByIdAndApplication_Id(
                        scheduleId, applicationId)
                .orElseThrow(() ->
                        new NoSuchElementException(
                                "Schedule not found: " + scheduleId));
    }

    // Find calendar schedules owned by the current user
    @Transactional(readOnly = true)
    public List<Schedule> findByDateRange(
            LocalDateTime start,
            LocalDateTime end) {

        if (start == null || end == null ||
                !start.isBefore(end)) {

            throw new IllegalArgumentException(
                    "Invalid date range.");
        }

        Long userId =
                currentUserService.requireUserId();

        return scheduleRepository
                .findByApplication_UserIdAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtAscIdAsc(
                        userId,
                        start,
                        end);
    }

    // 4. Create schedule
    @Transactional
    public Schedule create(
            Long applicationId,
            Long selectionStageId,
            String title,
            String eventType,
            LocalDateTime startAt,
            LocalDateTime endAt,
            boolean dateOnly,
            String meetingUrl,
            String location) {

        Application application =
                findApplication(applicationId);

        SelectionStage stage =
                findStage(applicationId, selectionStageId);

        Schedule schedule = new Schedule();

        schedule.setApplication(application);
        schedule.setSelectionStage(stage);

        applyFields(
                schedule,
                title,
                eventType,
                startAt,
                endAt,
                dateOnly,
                meetingUrl,
                location);

        return scheduleRepository.save(schedule);
    }

    // 5. Update schedule
    @Transactional
    public Schedule update(
            Long applicationId,
            Long scheduleId,
            Long selectionStageId,
            String title,
            String eventType,
            LocalDateTime startAt,
            LocalDateTime endAt,
            boolean dateOnly,
            String meetingUrl,
            String location) {

        Schedule schedule =
                findById(applicationId, scheduleId);

        SelectionStage stage =
                findStage(applicationId, selectionStageId);

        schedule.setSelectionStage(stage);

        applyFields(
                schedule,
                title,
                eventType,
                startAt,
                endAt,
                dateOnly,
                meetingUrl,
                location);

        return scheduleRepository.save(schedule);
    }

    // 6. Delete schedule
    @Transactional
    public void delete(
            Long applicationId,
            Long scheduleId) {

        Schedule schedule =
                findById(applicationId, scheduleId);

        scheduleRepository.delete(schedule);
        scheduleRepository.flush();
    }

    // Verify that the application belongs to the current user
    private Application findApplication(Long applicationId) {

        if (applicationId == null) {

            throw new IllegalArgumentException(
                    "Application ID is required.");
        }

        return applicationService.findById(applicationId);
    }

    // Verify the stage belongs to the same application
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
                                "Selection stage does not belong " +
                                "to this application."));
    }

    // Validate and apply fields
    private void applyFields(
            Schedule schedule,
            String title,
            String eventType,
            LocalDateTime startAt,
            LocalDateTime endAt,
            boolean dateOnly,
            String meetingUrl,
            String location) {

        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException(
                    "Schedule title is required.");
        }

        String normalizedTitle = title.trim();

        if (normalizedTitle.length() > 200) {
            throw new IllegalArgumentException(
                    "Schedule title is too long.");
        }

        if (startAt == null) {
            throw new IllegalArgumentException(
                    "Start date is required.");
        }

        if (dateOnly && endAt != null) {
            throw new IllegalArgumentException(
                    "Date-only events cannot have an end time.");
        }

        LocalDateTime normalizedStart = dateOnly
                ? startAt.toLocalDate().atStartOfDay()
                : startAt;

        if (endAt != null &&
                !endAt.isAfter(normalizedStart)) {

            throw new IllegalArgumentException(
                    "End time must be after start time.");
        }

        String normalizedUrl = validateUrl(meetingUrl);
        String normalizedLocation = blankToNull(location);

        if (normalizedLocation != null &&
                normalizedLocation.length() > 255) {

            throw new IllegalArgumentException(
                    "Location is too long.");
        }

        schedule.setTitle(normalizedTitle);
        schedule.setEventType(normalizeEventType(eventType));
        schedule.setStartAt(normalizedStart);
        schedule.setEndAt(endAt);
        schedule.setDateOnly(dateOnly);
        schedule.setMeetingUrl(normalizedUrl);
        schedule.setLocation(normalizedLocation);
    }

    private String normalizeEventType(String eventType) {

        if (eventType == null || eventType.isBlank()) {
            throw new IllegalArgumentException(
                    "Event type is required.");
        }

        String normalized =
                eventType.trim().toUpperCase(Locale.ROOT);

        if (!VALID_EVENT_TYPES.contains(normalized)) {
            throw new IllegalArgumentException(
                    "Invalid event type: " + normalized);
        }

        return normalized;
    }

    private String validateUrl(String url) {

        String normalized = blankToNull(url);

        if (normalized == null) {
            return null;
        }

        if (normalized.length() > 2048) {
            throw new IllegalArgumentException(
                    "Meeting URL is too long.");
        }

        try {
            URI uri = URI.create(normalized);
            String scheme = uri.getScheme();

            if (scheme == null ||
                    (!scheme.equalsIgnoreCase("http") &&
                     !scheme.equalsIgnoreCase("https")) ||
                    uri.getHost() == null) {

                throw new IllegalArgumentException(
                        "Invalid meeting URL.");
            }

        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException(
                    "Invalid meeting URL.", ex);
        }

        return normalized;
    }

    private String blankToNull(String value) {

        return value == null || value.isBlank()
                ? null
                : value.trim();
    }
}
