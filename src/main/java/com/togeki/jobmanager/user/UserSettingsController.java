package com.togeki.jobmanager.user;

import java.util.NoSuchElementException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;

import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/settings")
public class UserSettingsController {

    private final UserSettingsService settingsService;

    private final SecurityContextLogoutHandler logoutHandler =
            new SecurityContextLogoutHandler();

    public UserSettingsController(
            UserSettingsService settingsService) {

        this.settingsService = settingsService;
    }


    // Display the current user's account settings
    @GetMapping
    public String settings(Model model) {

        try {

            model.addAttribute(
                    "settings",
                    settingsService.findSettings());

            return "settings/index";

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Account not found.");
        }
    }


    // Update only the display name
    @PostMapping("/profile")
    public String updateProfile(
            @RequestParam(
                name = "displayName",
                defaultValue = "")
            String displayName,

            RedirectAttributes redirectAttributes) {

        try {

            settingsService.updateDisplayName(
                    displayName);

            redirectAttributes.addFlashAttribute(
                    "profileSuccess",
                    "表示名を更新しました。");

        } catch (IllegalArgumentException ex) {

            redirectAttributes.addFlashAttribute(
                    "profileError",
                    ex.getMessage());

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Account not found.");
        }

        return "redirect:/settings";
    }


    // Change the password and terminate the current session
    @PostMapping("/password")
    public String changePassword(
            @RequestParam(
                name = "currentPassword",
                defaultValue = "")
            String currentPassword,

            @RequestParam(
                name = "newPassword",
                defaultValue = "")
            String newPassword,

            @RequestParam(
                name = "confirmPassword",
                defaultValue = "")
            String confirmPassword,

            HttpServletRequest request,
            HttpServletResponse response,
            RedirectAttributes redirectAttributes) {

        try {

            settingsService.changePassword(
                    currentPassword,
                    newPassword,
                    confirmPassword);

        } catch (IllegalArgumentException ex) {

            // Preserve the error message, never the submitted passwords
            redirectAttributes.addFlashAttribute(
                    "passwordError",
                    ex.getMessage());

            return "redirect:/settings";

        } catch (NoSuchElementException ex) {

            throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "Account not found.");
        }

        // The password transaction has committed successfully
        logoutHandler.logout(
                request,
                response,
                SecurityContextHolder.getContext()
                        .getAuthentication());

        return "redirect:/login?passwordChanged";
    }
}
