
package com.togeki.jobmanager.company;

import java.util.NoSuchElementException;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/companies")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    // List and search
    @GetMapping
    public String list(
            @RequestParam(required = false) String keyword,
            Model model) {

        model.addAttribute("companies",
                companyService.findAll(keyword));
        model.addAttribute("keyword",
                keyword == null ? "" : keyword);

        return "companies/list";
    }

    // New company form
    @GetMapping("/new")
    public String newForm(Model model) {

        model.addAttribute("companyForm", new CompanyForm());
        prepareForm(model, false, null);

        return "companies/form";
    }

    // Create company
    @PostMapping
    public String create(
            @Valid @ModelAttribute("companyForm") CompanyForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        if (result.hasErrors()) {
            prepareForm(model, false, null);
            return "companies/form";
        }

        try {
            companyService.create(
                    form.getName(),
                    form.getIndustry(),
                    form.getWebsiteUrl());

        } catch (IllegalArgumentException ex) {
            result.reject("invalid", ex.getMessage());
            prepareForm(model, false, null);
            return "companies/form";
        }

        redirectAttributes.addFlashAttribute(
                "successMessage", "企業を登録しました。");

        return "redirect:/companies";
    }

    // Edit company form
    @GetMapping("/{id}/edit")
    public String editForm(
            @PathVariable Long id,
            Model model) {

        Company company = getCompanyOr404(id);

        CompanyForm form = new CompanyForm();
        form.setName(company.getName());
        form.setIndustry(company.getIndustry());
        form.setWebsiteUrl(company.getWebsiteUrl());

        model.addAttribute("companyForm", form);
        prepareForm(model, true, id);

        return "companies/form";
    }

    // Update company
    @PostMapping("/{id}")
    public String update(
            @PathVariable Long id,
            @Valid @ModelAttribute("companyForm") CompanyForm form,
            BindingResult result,
            Model model,
            RedirectAttributes redirectAttributes) {

        getCompanyOr404(id);

        if (result.hasErrors()) {
            prepareForm(model, true, id);
            return "companies/form";
        }

        try {
            companyService.update(
                    id,
                    form.getName(),
                    form.getIndustry(),
                    form.getWebsiteUrl());

        } catch (IllegalArgumentException ex) {
            result.reject("invalid", ex.getMessage());
            prepareForm(model, true, id);
            return "companies/form";
        }

        redirectAttributes.addFlashAttribute(
                "successMessage", "企業情報を更新しました。");

        return "redirect:/companies";
    }

    // Delete company
    @PostMapping("/{id}/delete")
    public String delete(
            @PathVariable Long id,
            RedirectAttributes redirectAttributes) {

        try {
            companyService.delete(id);

            redirectAttributes.addFlashAttribute(
                    "successMessage", "企業を削除しました。");

        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Company not found", ex);

        } catch (IllegalStateException ex) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage",
                    "応募記録がある企業は削除できません。");
        }

        return "redirect:/companies";
    }

    private Company getCompanyOr404(Long id) {
        try {
            return companyService.findById(id);
        } catch (NoSuchElementException ex) {
            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND, "Company not found", ex);
        }
    }

    private void prepareForm(
            Model model, boolean editing, Long id) {

        model.addAttribute("editing", editing);
        model.addAttribute("companyId", id);
    }
}
