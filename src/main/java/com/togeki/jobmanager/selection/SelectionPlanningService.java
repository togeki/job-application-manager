
package com.togeki.jobmanager.selection;

import java.time.LocalDateTime;

import com.togeki.jobmanager.schedule.ScheduleService;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SelectionPlanningService {

    private final SelectionStageService stageService;
    private final ScheduleService scheduleService;

    public SelectionPlanningService(
            SelectionStageService stageService,
            ScheduleService scheduleService) {

        this.stageService = stageService;
        this.scheduleService = scheduleService;
    }

    // Create a selection stage and its optional schedule
    @Transactional
    public SelectionStage create(
            Long applicationId,
            SelectionPlanningForm form) {

        // Validate optional schedule information
        if (!form.isScheduleDateValid() ||
                !form.isScheduleTypeValid() ||
                !form.isScheduleTimeValid()) {

            throw new IllegalArgumentException(
                    "Invalid schedule information.");
        }

        // Generate the next display order
        int sortOrder = calculateNextSortOrder(applicationId);

        // Create the selection stage
        SelectionStage stage = stageService.create(
                applicationId,
                form.getStageName(),
                sortOrder,
                form.getStatus(),
                form.getResultAt(),
                form.getRemarks());

        // A stage can exist without a schedule
        if (!form.isAddSchedule()) {
            return stage;
        }

        // Create and link the optional schedule
        scheduleService.create(
                applicationId,
                stage.getId(),
                stage.getStageName(),
                form.getEventType(),
                toStartAt(form),
                toEndAt(form),
                form.isDateOnly(),
                form.getMeetingUrl(),
                form.getLocation());

        return stage;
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

    // Convert the date and start time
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
