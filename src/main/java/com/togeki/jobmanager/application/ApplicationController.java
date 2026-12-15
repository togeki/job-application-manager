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

import com.togeki.jobmanager.schedule.DetailScheduleForm;

import com.togeki.jobmanager.todo.TodoForm;
import com.togeki.jobmanager.todo.TodoService;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.text.Normalizer;
import java.util.Locale;

import com.togeki.jobmanager.todo.Todo;

import com.togeki.jobmanager.company.Company;

import java.util.HashSet;
import java.util.Set;

import java.time.LocalDate;

import com.togeki.jobmanager.experience.ExperienceForm;
import com.togeki.jobmanager.experience.ExperienceService;

import com.togeki.jobmanager.experience.ExperiencePostService;

import com.togeki.jobmanager.note.NoteForm;
import com.togeki.jobmanager.note.NoteService;

import com.togeki.jobmanager.attachment.AttachmentService;

@Controller
@RequestMapping("/applications")
public class ApplicationController {
        
    private final ApplicationService applicationService;
    private final CompanyService companyService;
    private final SelectionStageService stageService;
    private final ScheduleService scheduleService;
    private final ApplicationBasicInfoService basicInfoService;
    private final SelectionPlanningService planningService;
    private final ApplicationRegistrationService registrationService;
    private final TodoService todoService;
    private final ApplicationOverviewService overviewService;
    private final ExperienceService experienceService;
    private final ExperiencePostService experiencePostService;
    private final NoteService noteService;
    private final AttachmentService attachmentService;

    public ApplicationController(
            ApplicationService applicationService,
            CompanyService companyService,
            SelectionStageService stageService,
            ScheduleService scheduleService,
            ApplicationBasicInfoService basicInfoService,
            SelectionPlanningService planningService,
            ApplicationRegistrationService registrationService,
            TodoService todoService,
            ApplicationOverviewService overviewService,
            ExperienceService experienceService,
            ExperiencePostService experiencePostService,
            NoteService noteService,
            AttachmentService attachmentService) {

        this.applicationService = applicationService;
        this.companyService = companyService;
        this.stageService = stageService;
        this.scheduleService = scheduleService;
        this.basicInfoService = basicInfoService;
        this.planningService = planningService;
        this.registrationService = registrationService;
        this.todoService = todoService;
        this.overviewService = overviewService;
        this.experienceService = experienceService;
        this.experiencePostService = experiencePostService;
        this.noteService = noteService;
        this.attachmentService = attachmentService;
    }
    
    // Application list with search and status filters
    @GetMapping
    public String list(

            @RequestParam(defaultValue = "")
            String keyword,

            @RequestParam(defaultValue = "all")
            String status,

            Model model) {

        Map<String, String> statusOptions =
                applicationStatusOptions();

        // Normalize the selected status
        String currentStatus =
                statusOptions.containsKey(status)
                    ? status
                    : "all";

        String searchKeyword = keyword.strip();

        String normalizedKeyword =
                normalizeSearch(searchKeyword);

        List<Application> allApplications =
                applicationService.findAll();

        // Apply search and status filters
        List<Application> applications =
                allApplications.stream()

                    .filter(application ->
                        "all".equals(currentStatus)
                        || currentStatus.equals(
                                application.getStatus()))

                    .filter(application -> {

                        String searchableText =
                                application.getCompany().getName()
                                + " "
                                + application.getPositionName();

                        return normalizeSearch(searchableText)
                                .contains(normalizedKeyword);
                    })

                    .toList();

        // Calculate the next action for visible applications
        Map<Long, NextAction> nextActions =
                overviewService.findNextActions(
                        applications,
                        LocalDateTime.now(
                                ZoneId.of("Asia/Tokyo")));

        model.addAttribute(
                "applications", applications);

        model.addAttribute(
                "totalCount", allApplications.size());

        model.addAttribute(
                "keyword", searchKeyword);

        model.addAttribute(
                "currentStatus", currentStatus);

        model.addAttribute(
                "nextActions", nextActions);

        // Load all companies for registration
        List<Company> companies =
                companyService.findAll(null);

        // Identify companies with existing applications
        Set<Long> appliedCompanyIds =
                new HashSet<>();

        for (Application application : allApplications) {

            appliedCompanyIds.add(
                    application.getCompany().getId());
        }

        // Keep companies without application records accessible
        List<Company> unappliedCompanies =
                companies.stream()

                        .filter(company ->
                            !appliedCompanyIds.contains(
                                company.getId()))

                        .toList();

        model.addAttribute(
                "companies", companies);

        model.addAttribute(
                "unappliedCompanies", unappliedCompanies);

        model.addAttribute(
                "statusOptions", statusOptions);

        // Preserve submitted registration values
        if (!model.containsAttribute("registrationForm")) {

            model.addAttribute(
                    "registrationForm",
                    new ApplicationRegistrationForm());
        }

        return "applications/list";
    }

    // Normalize text for case-insensitive searching
    private String normalizeSearch(String value) {

        return Normalizer
                .normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT);
    }


    // Register a company and application in one operation
    @PostMapping("/register")
    public String register(
            @Valid @ModelAttribute("registrationForm")
            ApplicationRegistrationForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (!result.hasErrors()) {

            try {

                Application application =
                        registrationService.register(form);

                redirectAttributes.addFlashAttribute(
                        "successMessage",
                        "応募情報を登録しました。");

                return "redirect:/applications/"
                        + application.getId();

            } catch (NoSuchElementException ex) {

                result.rejectValue(
                        "companyId",
                        "notFound",
                        "選択した企業が見つかりません。");

            } catch (IllegalArgumentException ex) {

                if ("Invalid website URL."
                        .equals(ex.getMessage())) {

                    result.rejectValue(
                            "websiteUrl",
                            "invalid",
                            "企業公式サイトのURLを確認してください。");

                } else if ("Invalid job posting URL."
                        .equals(ex.getMessage())) {

                    result.rejectValue(
                            "jobPostingUrl",
                            "invalid",
                            "求人情報のURLを確認してください。");

                } else {

                    result.reject(
                            "invalid",
                            "入力内容を確認してください。");
                }
            }
        }

        // Reopen the registration dialog with validation errors
        model.addAttribute(
                "registrationDialogOpen", true);

        return list("", "all", model);
    }

    // Application detail

    // Application detail
    @GetMapping("/{id}")
    public String detail(
            @PathVariable Long id,

            @RequestParam(defaultValue = "private")
            String experienceView,

            @RequestParam(defaultValue = "")
            String communityYear,

            @RequestParam(defaultValue = "all")
            String communityType,

            @RequestParam(defaultValue = "0")
            int communityPage,

            Model model) {

        return renderDetail(
                id,
                model,
                "community".equals(experienceView),
                communityYear,
                communityType,
                communityPage);
    }


    // Preserve existing detail rendering for form errors
    private String renderDetail(
            Long id,
            Model model) {

        return renderDetail(
                id,
                model,
                false,
                "",
                "all",
                0);
    }


    // Prepare application detail data
    private String renderDetail(
            Long id,
            Model model,
            boolean showCommunity,
            String communityYear,
            String communityType,
            int communityPage) {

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

        // Restore the edit mode after validation errors
        Long editingStageId =
                (Long) model.getAttribute("planningEditStageId");

        if (editingStageId != null) {

            boolean stageOnly =
                    model.getAttribute("planningEditScheduleId") == null
                    && !schedulesByStage
                            .getOrDefault(editingStageId, List.of())
                            .isEmpty();

            model.addAttribute("planningStageOnly", stageOnly);
        }

        // Initialize the schedule dialog form
        if (!model.containsAttribute("detailScheduleForm")) {

            model.addAttribute(
                    "detailScheduleForm",
                    new DetailScheduleForm());
        }

        // Load tasks belonging to this application
        List<Todo> todos =
                todoService.findByApplicationId(id);

        // Group tasks by selection stage
        Map<Long, List<Todo>> tasksByStage =
                new LinkedHashMap<>();

        for (SelectionStage stage : stages) {

            tasksByStage.put(
                    stage.getId(), new ArrayList<>());
        }

        for (Todo todo : todos) {

            if (todo.getSelectionStage() != null) {

                tasksByStage
                        .computeIfAbsent(
                                todo.getSelectionStage().getId(),
                                key -> new ArrayList<>())
                        .add(todo);
            }
        }

        model.addAttribute(
                "tasksByStage", tasksByStage);

        // Initialize the task dialog form
        if (!model.containsAttribute("todoForm")) {

            model.addAttribute(
                    "todoForm",
                    new TodoForm());
        }

        // Load private selection experiences
        model.addAttribute(
                "experiences",
                experienceService.findByApplicationId(id));
        
        // Load publication status for private experiences
        model.addAttribute(
                "publishedExperienceIds",
                experiencePostService
                        .findPublishedExperienceIds(id));
                        
        if (!model.containsAttribute("experienceForm")) {

            model.addAttribute(
                    "experienceForm",
                    new ExperienceForm());
        }

        model.addAttribute(
                "experienceToday",
                LocalDate.now(ZoneId.of("Asia/Tokyo")));

        Map<String, String> experienceTypes =
                new LinkedHashMap<>();

        experienceTypes.put("INTERVIEW", "面接");
        experienceTypes.put("EXAM", "試験・適性検査");
        experienceTypes.put("BRIEFING", "会社説明会");
        experienceTypes.put("DOCUMENT", "書類選考");
        experienceTypes.put(
                "GROUP_DISCUSSION",
                "グループディスカッション");
        experienceTypes.put("OTHER", "その他");

        model.addAttribute(
                "experienceTypes",
                experienceTypes);

        Map<String, String> experienceFormats =
                new LinkedHashMap<>();

        experienceFormats.put("ONLINE", "オンライン");
        experienceFormats.put("ONSITE", "対面");
        experienceFormats.put("WEB_TEST", "Web受検");
        experienceFormats.put("OTHER", "その他");

        model.addAttribute(
                "experienceFormats",
                experienceFormats);
                
        // Load community data only when the community tab is requested
        if (showCommunity) {

            model.addAttribute(
                    "communityPage",
                    experiencePostService.findCommunityPosts(
                            id,
                            communityYear,
                            communityType,
                            communityPage));
        }

        // Load private notes belonging to this application
        var notes =
                noteService.findByApplicationId(id);

        model.addAttribute("notes", notes);

        // Preserve submitted values after validation errors
        if (!model.containsAttribute("noteForm")) {

            model.addAttribute(
                    "noteForm",
                    new NoteForm());
        }


        // Load private files and account-wide storage usage
        var attachmentList =
                attachmentService.findByApplicationId(id);

        model.addAttribute(
                "attachmentList",
                attachmentList);

        // Group already-loaded attachments by their owned note
        Map<Long, List<AttachmentService.AttachmentView>>
                noteAttachments = new LinkedHashMap<>();

        for (var note : notes) {

            noteAttachments.put(
                    note.id(),
                    new ArrayList<>());
        }

        for (var file : attachmentList.attachments()) {

            if (file.noteId() != null
                    && noteAttachments.containsKey(file.noteId())) {

                noteAttachments
                        .get(file.noteId())
                        .add(file);
            }
        }

        model.addAttribute(
                "noteAttachments",
                noteAttachments);

        // Only unlinked files can be added to another note
        model.addAttribute(
                "unlinkedAttachments",
                attachmentList.attachments()
                        .stream()
                        .filter(file -> file.noteId() == null)
                        .toList());


        return "applications/detail";

    }

    // Create or update a task from the detail page
    @PostMapping({
            "/{id}/todos",
            "/{id}/todos/{todoId}"
    })
    public String saveTodo(
            @PathVariable Long id,
            @PathVariable(required = false) Long todoId,
            @Valid @ModelAttribute("todoForm") TodoForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        try {

            // Verify task ownership before editing
            if (todoId != null) {

                todoService.findById(id, todoId);
            }

            if (!result.hasErrors()) {

                if (todoId == null) {

                    todoService.create(id, form);

                } else {

                    todoService.update(id, todoId, form);
                }
            }

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Todo or application not found", ex);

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

        // Preserve the submitted form after validation errors
        if (result.hasErrors()) {

            model.addAttribute("todoDialogOpen", true);

            model.addAttribute("todoEditId", todoId);

            return renderDetail(id, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                todoId == null
                        ? "タスクを登録しました。"
                        : "タスクを更新しました。");

        return "redirect:/applications/" + id;
    }

    // Mark a task as completed or incomplete
    @PostMapping("/{id}/todos/{todoId}/completion")
    public String updateTodoCompletion(
            @PathVariable Long id,
            @PathVariable Long todoId,
            @RequestParam boolean completed,
            RedirectAttributes redirectAttributes) {

        try {

            todoService.setCompleted(
                    id, todoId, completed);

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

        return "redirect:/applications/" + id;
    }

    // Delete a task
    @PostMapping("/{id}/todos/{todoId}/delete")
    public String deleteTodo(
            @PathVariable Long id,
            @PathVariable Long todoId,
            RedirectAttributes redirectAttributes) {

        try {

            todoService.delete(id, todoId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Todo not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "タスクを削除しました。");

        return "redirect:/applications/" + id;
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
            @RequestParam(required = false) Long beforeStageId,
            @Valid @ModelAttribute("planningForm")
            SelectionPlanningForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        // Preserve the insertion position after validation errors
        model.addAttribute(
                "planningBeforeStageId", beforeStageId);

        if (result.hasErrors()) {

            model.addAttribute(
                    "planningDialogOpen", true);

            return renderDetail(id, model);
        }

        try {

            planningService.create(id, form, beforeStageId);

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

            } else if ("Select an existing deadline to update."
                    .equals(ex.getMessage())) {

            result.reject(
                    "deadlineConflict",
                    "登録済みの期限があります。"
                    + "既存のタスクを編集してください。");

            } else if ("Invalid deadline task."
                    .equals(ex.getMessage())) {

            result.reject(
                    "deadlineInvalid",
                    "期限タスクの状態が変更されています。"
                    + "入力内容を確認してください。");

            } else {

            result.reject(
                    "invalid",
                    "入力内容を確認してください。");
            }
            model.addAttribute(
                    "planningDialogOpen", true);

            return renderDetail(id, model);
        }

        String message;

        if (form.hasSchedule() && form.hasDeadline()) {

        message = "選考ステップ・日程・期限を登録しました。";

        } else if (form.hasDeadline()) {

        message = "選考ステップと期限を登録しました。";

        } else if (form.hasSchedule()) {

        message = "選考ステップと日程を登録しました。";

        } else {

        message = "選考ステップを登録しました。";
        }

        redirectAttributes.addFlashAttribute(
                "successMessage", message);

        return "redirect:/applications/" + id;
    }

    // Create a schedule from the application detail page
    @PostMapping("/{id}/detail-schedules")
    public String createDetailSchedule(
            @PathVariable Long id,
            @RequestParam(required = false) Long stageId,
            @Valid @ModelAttribute("detailScheduleForm")
            DetailScheduleForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        return saveDetailSchedule(
                id, null, stageId, form,
                result, model, redirectAttributes);
    }

    // Update an existing schedule from the detail page
    @PostMapping("/{id}/detail-schedules/{scheduleId}")
    public String updateDetailSchedule(
            @PathVariable Long id,
            @PathVariable Long scheduleId,
            @Valid @ModelAttribute("detailScheduleForm")
            DetailScheduleForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        Schedule schedule =
                getDetailScheduleOr404(id, scheduleId);

        // Preserve the existing stage association
        Long stageId = schedule.getSelectionStage() == null
                ? null
                : schedule.getSelectionStage().getId();

        return saveDetailSchedule(
                id, scheduleId, stageId, form,
                result, model, redirectAttributes);
    }

    // Shared create and update logic
    private String saveDetailSchedule(
            Long applicationId,
            Long scheduleId,
            Long stageId,
            DetailScheduleForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        SelectionStage stage = stageId == null
                ? null
                : getDetailStageOr404(applicationId, stageId);

        if (!result.hasErrors()) {

            try {

                if (scheduleId == null) {

                    scheduleService.create(
                            applicationId,
                            stageId,
                            form.getTitle(),
                            form.getEventType(),
                            form.toStartAt(),
                            form.toEndAt(),
                            form.isDateOnly(),
                            form.getMeetingUrl(),
                            form.getLocation());

                } else {

                    scheduleService.update(
                            applicationId,
                            scheduleId,
                            stageId,
                            form.getTitle(),
                            form.getEventType(),
                            form.toStartAt(),
                            form.toEndAt(),
                            form.isDateOnly(),
                            form.getMeetingUrl(),
                            form.getLocation());
                }

            } catch (NoSuchElementException ex) {

                throw new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Related record not found", ex);

            } catch (IllegalArgumentException ex) {

                if ("Invalid meeting URL."
                        .equals(ex.getMessage())) {

                    result.rejectValue(
                            "meetingUrl",
                            "invalid",
                            "Web会議URLを確認してください。");

                } else {

                    result.reject(
                            "invalid",
                            "日程の入力内容を確認してください。");
                }
            }
        }

        // Reopen the same dialog after validation errors
        if (result.hasErrors()) {

            model.addAttribute(
                    "detailScheduleDialogOpen", true);

            model.addAttribute(
                    "detailScheduleEditId", scheduleId);

            model.addAttribute(
                    "detailScheduleStageId", stageId);

            model.addAttribute(
                    "detailScheduleStageName",
                    stage == null ? null : stage.getStageName());

            return renderDetail(applicationId, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                scheduleId == null
                        ? "日程を登録しました。"
                        : "日程を更新しました。");

        return "redirect:/applications/" + applicationId;
    }

    // Delete a schedule without deleting its selection stage
    @PostMapping("/{id}/detail-schedules/{scheduleId}/delete")
    public String deleteDetailSchedule(
            @PathVariable Long id,
            @PathVariable Long scheduleId,
            RedirectAttributes redirectAttributes) {

        getDetailScheduleOr404(id, scheduleId);

        scheduleService.delete(id, scheduleId);

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "日程を削除しました。");

        return "redirect:/applications/" + id;
    }

    // Delete a selection stage from the detail page
    @PostMapping("/{id}/detail-stages/{stageId}/delete")
    public String deleteDetailStage(
            @PathVariable Long id,
            @PathVariable Long stageId,
            RedirectAttributes redirectAttributes) {

        getDetailStageOr404(id, stageId);

        try {

            stageService.delete(id, stageId);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "選考ステップを削除しました。");

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "関連する日程や記録があります。"
                    + "関連データを削除してからお試しください。");
        }

        return "redirect:/applications/" + id;
    }

    // Persist the selection stage display order
    @PostMapping("/{id}/detail-stages/reorder")
    public String reorderDetailStages(
            @PathVariable Long id,
            @RequestParam("stageIds") List<Long> stageIds,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        try {

            stageService.reorder(id, stageIds);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "選考順を更新しました。");

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found", ex);

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "選考順を更新できませんでした。"
                    + "最新の情報を確認してください。");
        }

        return "redirect:/applications/" + id;
    }

    // Verify schedule ownership
    private Schedule getDetailScheduleOr404(
            Long applicationId,
            Long scheduleId) {

        try {

            return scheduleService.findById(
                    applicationId, scheduleId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Schedule not found", ex);
        }
    }

    // Verify stage ownership
    private SelectionStage getDetailStageOr404(
            Long applicationId,
            Long stageId) {

        try {

            return stageService.findById(
                    applicationId, stageId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection stage not found", ex);
        }
    }

    // 2. New application form
    @GetMapping("/new")
    public String newForm(Model model) {

        model.addAttribute(
                "applicationForm",
                new ApplicationForm());

        return prepareForm(model, false, null);
    }

    // Update a selection stage and its schedule
    @PostMapping("/{id}/selection-planning/{stageId}")
    public String updateSelectionPlanning(
            @PathVariable Long id,
            @PathVariable Long stageId,
            @RequestParam(required = false) Long scheduleId,
            @Valid @ModelAttribute("planningForm")
            SelectionPlanningForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(id);

        try {

            // Verify the stage exists in this application
            stageService.findById(id, stageId);

            if (!result.hasErrors()) {
                planningService.update(
                        id, stageId, scheduleId, form);
            }

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection stage or schedule not found", ex);

        } catch (IllegalArgumentException ex) {

            if ("Invalid meeting URL.".equals(ex.getMessage())) {

                result.rejectValue(
                        "meetingUrl",
                        "invalid",
                        "Web会議URLを確認してください。");

            } else if ("Existing schedule requires an event date."
                    .equals(ex.getMessage())) {

                result.rejectValue(
                        "eventDate",
                        "required",
                        "登録済みの日程には実施日が必要です。");

            } else if ("Select an existing schedule to update."
                    .equals(ex.getMessage())) {

                result.reject(
                        "scheduleConflict",
                        "登録済みの日程があります。日程を選択して編集してください。");

            } else {

                result.reject(
                        "invalid",
                        "入力内容を確認してください。");
            }
        }

        if (result.hasErrors()) {

            model.addAttribute("planningDialogOpen", true);

            model.addAttribute(
                    "planningEditStageId", stageId);

            model.addAttribute(
                    "planningEditScheduleId", scheduleId);

            return renderDetail(id, model);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "選考ステップを更新しました。");

        return "redirect:/applications/" + id;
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
