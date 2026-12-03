
package com.togeki.jobmanager.application;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.company.CompanyService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;

import com.togeki.jobmanager.selection.SelectionStage;
import com.togeki.jobmanager.selection.SelectionStageService;
import com.togeki.jobmanager.schedule.Schedule;
import com.togeki.jobmanager.schedule.ScheduleService;

import com.togeki.jobmanager.selection.SelectionPlanningForm;
import com.togeki.jobmanager.selection.SelectionPlanningService;

@Controller
@RequestMapping("/applications")
public class ApplicationController {

    private final ApplicationService applicationService;
    private final CompanyService companyService;
    private final SelectionStageService stageService;
    private final ScheduleService scheduleService;
    private final ApplicationBasicInfoService basicInfoService;
    private final SelectionPlanningService planningService;

    public ApplicationController(
            ApplicationService applicationService,
            CompanyService companyService,
            SelectionStageService stageService,
            ScheduleService scheduleService,
            ApplicationBasicInfoService basicInfoService,
            SelectionPlanningService planningService) {

    this.applicationService = applicationService;
    this.companyService = companyService;
    this.stageService = stageService;
    this.scheduleService = scheduleService;
    this.basicInfoService = basicInfoService;
    this.planningService = planningService;
    }

    // 1. Application list
    @GetMapping
    public String list(Model model) {

        model.addAttribute(
                "applications",
                applicationService.findAll());

        return "applications/list";
    }

    // Application detail
    @GetMapping("/{id}")
    public String detail(
            @PathVariable Long id,
            Model model) {

        return renderDetail(id, model);
    }

    // Prepare application detail data
    private String renderDetail(
            Long id,
            Model model) {

        Application jobApplication =
                getApplicationOr404(id);

        List<SelectionStage> stages =
                stageService.findByApplicationId(id);

        List<Schedule> schedules =
                scheduleService.findByApplicationId(id);

        // Group schedules by selection stage
        Map<Long, List<Schedule>> schedulesByStage =
                new LinkedHashMap<>();

        List<Schedule> independentSchedules =
                new ArrayList<>();

        // Initialize an empty schedule list for each stage
        for (SelectionStage stage : stages) {
            schedulesByStage.put(
                    stage.getId(),
                    new ArrayList<>());
        }

        // Separate linked and independent schedules
        for (Schedule schedule : schedules) {

            SelectionStage stage =
                    schedule.getSelectionStage();

            if (stage == null) {

                independentSchedules.add(schedule);

            } else {

                schedulesByStage
                        .computeIfAbsent(
                                stage.getId(),
                                key -> new ArrayList<>())
                        .add(schedule);
            }
        }

        model.addAttribute(
                "jobApplication", jobApplication);

        model.addAttribute(
                "stages", stages);

        model.addAttribute(
                "schedulesByStage", schedulesByStage);

        model.addAttribute(
                "independentSchedules", independentSchedules);

        // Initialize the form only when it does not exist
        if (!model.containsAttribute("basicInfoForm")) {

            model.addAttribute(
                    "basicInfoForm",
                    ApplicationBasicInfoForm.from(jobApplication));
        }

        model.addAttribute(
                "statusOptions", applicationStatusOptions());

        // Initialize the selection planning form
        if (!model.containsAttribute("planningForm")) {

            model.addAttribute(
                    "planningForm",
                    new SelectionPlanningForm());
        }

        return "applications/detail";
    }

    // Update company and application basic information
    @PostMapping("/{id}/basic-info")
    public String updateBasicInfo(
            @PathVariable Long id,
            @Valid @ModelAttribute("basicInfoForm")
            ApplicationBasicInfoForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        // Keep the dialog open when validation fails
        if (result.hasErrors()) {

            model.addAttribute(
                    "basicInfoDialogOpen", true);

            return renderDetail(id, model);
        }

        try {

            basicInfoService.update(id, form);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Related record not found", ex);

        } catch (IllegalArgumentException ex) {

            if ("Invalid website URL.".equals(ex.getMessage())) {

                result.rejectValue(
                        "websiteUrl",
                        "invalid",
                        "企業公式サイトのURLを確認してください。");

            } else if ("Invalid job posting URL.".equals(ex.getMessage())) {

                result.rejectValue(
                        "jobPostingUrl",
                        "invalid",
                        "求人情報のURLを確認してください。");

            } else {

                result.reject(
                        "invalid",
                        "入力内容を確認してください。");
            }

            model.addAttribute(
                    "basicInfoDialogOpen", true);

            return renderDetail(id, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "基本情報を更新しました。");

        return "redirect:/applications/" + id;
    }

    // Create a selection stage with an optional schedule
    @PostMapping("/{id}/selection-planning")
    public String createSelectionPlanning(
            @PathVariable Long id,
            @Valid @ModelAttribute("planningForm")
            SelectionPlanningForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        if (result.hasErrors()) {

            model.addAttribute(
                    "planningDialogOpen", true);

            return renderDetail(id, model);
        }

        try {

            planningService.create(id, form);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found", ex);

        } catch (IllegalArgumentException ex) {

            if ("Invalid meeting URL.".equals(ex.getMessage())) {

                result.rejectValue(
                        "meetingUrl",
                        "invalid",
                        "Web会議URLを確認してください。");

            } else if ("Sort order is already used."
                    .equals(ex.getMessage())) {

                result.reject(
                        "duplicateOrder",
                        "表示順が重複しました。もう一度お試しください。");

            } else {

                result.reject(
                        "invalid",
                        "入力内容を確認してください。");
            }

            model.addAttribute(
                    "planningDialogOpen", true);

            return renderDetail(id, model);
        }

        String message = form.isAddSchedule()
                ? "選考ステップと日程を登録しました。"
                : "選考ステップを登録しました。";

        redirectAttributes.addFlashAttribute(
                "successMessage", message);

        return "redirect:/applications/" + id;
    }

    // 2. New application form
    @GetMapping("/new")
    public String newForm(Model model) {

        model.addAttribute(
                "applicationForm",
                new ApplicationForm());

        return prepareForm(model, false, null);
    }

    // 3. Create application
    @PostMapping
    public String create(
            @Valid @ModelAttribute("applicationForm")
            ApplicationForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (result.hasErrors()) {
            return prepareForm(model, false, null);
        }

        try {
            applicationService.create(
                    form.getCompanyId(),
                    form.getPositionName(),
                    form.getRecruitmentYear(),
                    form.getJobPostingUrl(),
                    form.getStatus(),
                    form.getAppliedAt());

        } catch (NoSuchElementException ex) {

            result.rejectValue(
                    "companyId",
                    "notFound",
                    "選択した企業が見つかりません。");

            return prepareForm(model, false, null);

        } catch (IllegalArgumentException ex) {

            result.reject("invalid", ex.getMessage());
            return prepareForm(model, false, null);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "応募情報を登録しました。");

        return "redirect:/applications";
    }

    // 4. Edit application form
    @GetMapping("/{id}/edit")
    public String editForm(
            @PathVariable Long id,
            Model model) {

        Application application = getApplicationOr404(id);

        ApplicationForm form = new ApplicationForm();

        form.setCompanyId(
                application.getCompany().getId());

        form.setPositionName(
                application.getPositionName());

        form.setRecruitmentYear(
                application.getRecruitmentYear());

        form.setJobPostingUrl(
                application.getJobPostingUrl());

        form.setStatus(
                application.getStatus());

        form.setAppliedAt(
                application.getAppliedAt());

        model.addAttribute("applicationForm", form);

        return prepareForm(model, true, id);
    }

    // 5. Update application
    @PostMapping("/{id}")
    public String update(
            @PathVariable Long id,
            @Valid @ModelAttribute("applicationForm")
            ApplicationForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        if (result.hasErrors()) {
            return prepareForm(model, true, id);
        }

        try {
            applicationService.update(
                    id,
                    form.getCompanyId(),
                    form.getPositionName(),
                    form.getRecruitmentYear(),
                    form.getJobPostingUrl(),
                    form.getStatus(),
                    form.getAppliedAt());

        } catch (NoSuchElementException ex) {

            result.rejectValue(
                    "companyId",
                    "notFound",
                    "選択した企業が見つかりません。");

            return prepareForm(model, true, id);

        } catch (IllegalArgumentException ex) {

            result.reject("invalid", ex.getMessage());
            return prepareForm(model, true, id);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "応募情報を更新しました。");

        return "redirect:/applications";
    }

    // 6. Delete application
    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {

        try {
            applicationService.delete(id);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "応募情報を削除しました。");

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found",
                    ex);

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "関連する記録があるため削除できません。");
        }

        return "redirect:/applications";
    }

    // Convert missing applications into HTTP 404
    private Application getApplicationOr404(Long id) {

        try {
            return applicationService.findById(id);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found",
                    ex);
        }
    }

    // Common settings for create/edit forms
    private String prepareForm(
            Model model,
            boolean editing,
            Long id) {

        model.addAttribute("editing", editing);
        model.addAttribute("applicationId", id);

        // Companies for the dropdown menu
        model.addAttribute(
                "companies",
                companyService.findAll(null));

        // Application status choices
        model.addAttribute(
                "statusOptions", applicationStatusOptions());

        return "applications/form";
    }
    // Shared application status options
    private Map<String, String> applicationStatusOptions() {

        Map<String, String> statuses =
                new LinkedHashMap<>();

        statuses.put("CONSIDERING", "検討中");
        statuses.put("APPLIED", "応募済み");
        statuses.put("SCREENING", "選考中");
        statuses.put("OFFER", "内定");
        statuses.put("REJECTED", "不合格");
        statuses.put("WITHDRAWN", "辞退");

        return statuses;
    }
}
