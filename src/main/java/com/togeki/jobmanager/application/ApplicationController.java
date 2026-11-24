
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

@Controller
@RequestMapping("/applications")
public class ApplicationController {

    private final ApplicationService applicationService;
    private final CompanyService companyService;

    public ApplicationController(
            ApplicationService applicationService,
            CompanyService companyService) {

        this.applicationService = applicationService;
        this.companyService = companyService;
    }

    // 1. Application list
    @GetMapping
    public String list(Model model) {

        model.addAttribute(
                "applications",
                applicationService.findAll());

        return "applications/list";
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
        Map<String, String> statuses = new LinkedHashMap<>();

        statuses.put("CONSIDERING", "検討中");
        statuses.put("APPLIED", "応募済み");
        statuses.put("SCREENING", "選考中");
        statuses.put("OFFER", "内定");
        statuses.put("REJECTED", "不合格");
        statuses.put("WITHDRAWN", "辞退");

        model.addAttribute("statusOptions", statuses);

        return "applications/form";
    }
}
