
package com.togeki.jobmanager.selection;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.NoSuchElementException;

import com.togeki.jobmanager.application.Application;
import com.togeki.jobmanager.application.ApplicationService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/applications/{applicationId}/stages")
public class SelectionStageController {

    private final SelectionStageService stageService;
    private final ApplicationService applicationService;

    public SelectionStageController(
            SelectionStageService stageService,
            ApplicationService applicationService) {

        this.stageService = stageService;
        this.applicationService = applicationService;
    }

    // 1. List stages for an application
    @GetMapping
    public String list(
            @PathVariable Long applicationId,
            Model model) {

        Application application =
                getApplicationOr404(applicationId);

        model.addAttribute("jobApplication", application);
        model.addAttribute(
                "stages",
                stageService.findByApplicationId(applicationId));

        return "selection/list";
    }

    // 2. Show new stage form
    @GetMapping("/new")
    public String newForm(
            @PathVariable Long applicationId,
            Model model) {

        getApplicationOr404(applicationId);

        model.addAttribute(
                "stageForm",
                new SelectionStageForm());

        return prepareForm(model, applicationId, false, null);
    }

    // 3. Create a stage
    @PostMapping
    public String create(
            @PathVariable Long applicationId,
            @Valid @ModelAttribute("stageForm")
            SelectionStageForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getApplicationOr404(applicationId);

        if (result.hasErrors()) {
            return prepareForm(model, applicationId, false, null);
        }

        try {
            stageService.create(
                    applicationId,
                    form.getStageName(),
                    form.getSortOrder(),
                    form.getStatus(),
                    form.getResultAt(),
                    form.getRemarks());

        } catch (IllegalArgumentException ex) {

            addServiceError(result, ex);

            return prepareForm(model, applicationId, false, null);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "選考ステップを登録しました。");

        return redirectToList(applicationId);
    }

    // 4. Show edit form
    @GetMapping("/{stageId}/edit")
    public String editForm(
            @PathVariable Long applicationId,
            @PathVariable Long stageId,
            Model model) {

        SelectionStage stage =
                getStageOr404(applicationId, stageId);

        SelectionStageForm form =
                new SelectionStageForm();

        form.setStageName(stage.getStageName());
        form.setSortOrder(stage.getSortOrder());
        form.setStatus(stage.getStatus());
        form.setResultAt(stage.getResultAt());
        form.setRemarks(stage.getRemarks());

        model.addAttribute("stageForm", form);

        return prepareForm(model, applicationId, true, stageId);
    }

    // 5. Update a stage
    @PostMapping("/{stageId}")
    public String update(
            @PathVariable Long applicationId,
            @PathVariable Long stageId,
            @Valid @ModelAttribute("stageForm")
            SelectionStageForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getStageOr404(applicationId, stageId);

        if (result.hasErrors()) {
            return prepareForm(model, applicationId, true, stageId);
        }

        try {
            stageService.update(
                    applicationId,
                    stageId,
                    form.getStageName(),
                    form.getSortOrder(),
                    form.getStatus(),
                    form.getResultAt(),
                    form.getRemarks());

        } catch (IllegalArgumentException ex) {

            addServiceError(result, ex);

            return prepareForm(model, applicationId, true, stageId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection stage not found", ex);
        }

        redirectAttributes.addFlashAttribute(
                "successMessage",
                "選考ステップを更新しました。");

        return redirectToList(applicationId);
    }

    // 6. Delete a stage
    @PostMapping("/{stageId}/delete")
    public String delete(
            @PathVariable Long applicationId,
            @PathVariable Long stageId,
            RedirectAttributes redirectAttributes) {

        try {
            stageService.delete(applicationId, stageId);

            redirectAttributes.addFlashAttribute(
                    "successMessage",
                    "選考ステップを削除しました。");

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection stage not found", ex);

        } catch (IllegalStateException ex) {

            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "関連データがあるため削除できません。");
        }

        return redirectToList(applicationId);
    }

    // Verify application existence
    private Application getApplicationOr404(Long applicationId) {

        try {
            return applicationService.findById(applicationId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Application not found", ex);
        }
    }

    // Verify stage belongs to the application
    private SelectionStage getStageOr404(
            Long applicationId,
            Long stageId) {

        try {
            return stageService.findById(applicationId, stageId);

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Selection stage not found", ex);
        }
    }

    // Prepare data shared by new and edit forms
    private String prepareForm(
            Model model,
            Long applicationId,
            boolean editing,
            Long stageId) {

        model.addAttribute(
                "jobApplication",
                getApplicationOr404(applicationId));

        model.addAttribute("applicationId", applicationId);
        model.addAttribute("editing", editing);
        model.addAttribute("stageId", stageId);

        Map<String, String> statuses = new LinkedHashMap<>();

        statuses.put("PENDING", "未実施");
        statuses.put("IN_PROGRESS", "進行中");
        statuses.put("WAITING_RESULT", "結果待ち");
        statuses.put("PASSED", "通過");
        statuses.put("FAILED", "不合格");
        statuses.put("SKIPPED", "省略");

        model.addAttribute("statusOptions", statuses);

        return "selection/form";
    }

    // Display duplicate order errors on sortOrder field
    private void addServiceError(
            BindingResult result,
            IllegalArgumentException ex) {

        if ("Sort order is already used."
                .equals(ex.getMessage())) {

            result.rejectValue(
                    "sortOrder",
                    "duplicate",
                    "この表示順は既に使用されています。");

        } else {

            result.reject("invalid", ex.getMessage());
        }
    }

    private String redirectToList(Long applicationId) {

        return "redirect:/applications/"
                + applicationId + "/stages";
    }
}
