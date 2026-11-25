
package com.togeki.jobmanager.schedule;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;
import com.togeki.jobmanager.selection.SelectionStageService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/applications/{applicationId}/schedules")
public class ScheduleController {

    private final ScheduleService scheduleService;
    private final ApplicationService applicationService;
    private final SelectionStageService stageService;

    public ScheduleController(
            ScheduleService scheduleService,
            ApplicationService applicationService,
            SelectionStageService stageService) {

        this.scheduleService = scheduleService;
        this.applicationService = applicationService;
        this.stageService = stageService;
    }

    // 1. List schedules
    @GetMapping
    public String list(
            @PathVariable Long applicationId,
            Model model) {

        model.addAttribute(
                "jobApplication",
                getApplicationOr404(applicationId));

        model.addAttribute(
                "schedules",
                scheduleService.findByApplicationId(applicationId));

        return "schedule/list";
    }

    // 2. Show new schedule form
    @GetMapping("/new")
    public String newForm(
            @PathVariable Long applicationId,
            Model model) {

        model.addAttribute("scheduleForm", new ScheduleForm());

        return prepareForm(model, applicationId, false, null);
    }

    // 3. Create schedule
    @PostMapping
    public String create(
            @PathVariable Long applicationId,
            @Valid @ModelAttribute("scheduleForm") ScheduleForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(applicationId);

        if (result.hasErrors()) {
            return prepareForm(model, applicationId, false, null);
        }

        try {
            scheduleService.create(
                    applicationId,
                    form.getSelectionStageId(),
                    form.getTitle(),
                    form.getEventType(),
                    toStartAt(form),
                    toEndAt(form),
                    form.isDateOnly(),
                    form.getMeetingUrl(),
                    form.getLocation());

        } catch (IllegalArgumentException ex) {
            result.reject("invalid", ex.getMessage());
            return prepareForm(model, applicationId, false, null);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "日程を登録しました。");

        return redirectToList(applicationId);
    }

    // 4. Show edit schedule form
    @GetMapping("/{scheduleId}/edit")
    public String editForm(
            @PathVariable Long applicationId,
            @PathVariable Long scheduleId,
            Model model) {

        Schedule schedule =
                getScheduleOr404(applicationId, scheduleId);

        ScheduleForm form = new ScheduleForm();

        if (schedule.getSelectionStage() != null) {
            form.setSelectionStageId(
                    schedule.getSelectionStage().getId());
        }

        form.setTitle(schedule.getTitle());
        form.setEventType(schedule.getEventType());
        form.setEventDate(schedule.getStartAt().toLocalDate());
        form.setDateOnly(schedule.isDateOnly());

        if (!schedule.isDateOnly()) {
            form.setStartTime(schedule.getStartAt().toLocalTime());

            if (schedule.getEndAt() != null) {
                form.setEndTime(schedule.getEndAt().toLocalTime());
            }
        }

        form.setMeetingUrl(schedule.getMeetingUrl());
        form.setLocation(schedule.getLocation());

        model.addAttribute("scheduleForm", form);

        return prepareForm(
                model, applicationId, true, scheduleId);
    }

    // 5. Update schedule
    @PostMapping("/{scheduleId}")
    public String update(
            @PathVariable Long applicationId,
            @PathVariable Long scheduleId,
            @Valid @ModelAttribute("scheduleForm") ScheduleForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getScheduleOr404(applicationId, scheduleId);

        if (result.hasErrors()) {
            return prepareForm(
                    model, applicationId, true, scheduleId);
        }

        try {
            scheduleService.update(
                    applicationId,
                    scheduleId,
                    form.getSelectionStageId(),
                    form.getTitle(),
                    form.getEventType(),
                    toStartAt(form),
                    toEndAt(form),
                    form.isDateOnly(),
                    form.getMeetingUrl(),
                    form.getLocation());

        } catch (IllegalArgumentException ex) {
            result.reject("invalid", ex.getMessage());

            return prepareForm(
                    model, applicationId, true, scheduleId);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "日程を更新しました。");

        return redirectToList(applicationId);
    }

    // 6. Delete schedule
    @PostMapping("/{scheduleId}/delete")
    public String delete(
            @PathVariable Long applicationId,
            @PathVariable Long scheduleId,
            RedirectAttributes redirectAttributes) {

        getScheduleOr404(applicationId, scheduleId);

        scheduleService.delete(applicationId, scheduleId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "日程を削除しました。");

        return redirectToList(applicationId);
    }

    // Convert form date and time to LocalDateTime
    private LocalDateTime toStartAt(ScheduleForm form) {

        if (form.isDateOnly()) {
            return form.getEventDate().atStartOfDay();
        }

        return LocalDateTime.of(
                form.getEventDate(),
                form.getStartTime());
    }

    private LocalDateTime toEndAt(ScheduleForm form) {

        if (form.isDateOnly() || form.getEndTime() == null) {
            return null;
        }

        return LocalDateTime.of(
                form.getEventDate(),
                form.getEndTime());
    }

    // Application existence check
    private Application getApplicationOr404(Long applicationId) {

        try {
            return applicationService.findById(applicationId);

        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found", ex);
        }
    }

    // Schedule existence and ownership check
    private Schedule getScheduleOr404(
            Long applicationId, Long scheduleId) {

        try {
            return scheduleService.findById(
                    applicationId, scheduleId);

        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Schedule not found", ex);
        }
    }

    // Common form data
    private String prepareForm(
            Model model,
            Long applicationId,
            boolean editing,
            Long scheduleId) {

        model.addAttribute(
                "jobApplication",
                getApplicationOr404(applicationId));

        model.addAttribute("applicationId", applicationId);
        model.addAttribute("editing", editing);
        model.addAttribute("scheduleId", scheduleId);

        // Selection stage dropdown options
        model.addAttribute(
                "stages",
                stageService.findByApplicationId(applicationId));

        // Event type dropdown options
        Map<String, String> types = new LinkedHashMap<>();

        types.put("INTERVIEW", "面接");
        types.put("EXAM", "試験");
        types.put("BRIEFING", "説明会");
        types.put("OTHER", "その他");

        model.addAttribute("eventTypeOptions", types);

        return "schedule/form";
    }

    private String redirectToList(Long applicationId) {

        return "redirect:/applications/"
                + applicationId + "/schedules";
    }
}
