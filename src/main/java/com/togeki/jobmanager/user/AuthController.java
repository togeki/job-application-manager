package com.togeki.jobmanager.user;

import jakarta.validation.Valid;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.WebDataBinder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.InitBinder;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class AuthController {

    private final UserRegistrationService registrationService;
    private final CurrentUserService currentUserService;

    public AuthController(
            UserRegistrationService registrationService,
            CurrentUserService currentUserService) {

        this.registrationService = registrationService;
        this.currentUserService = currentUserService;
    }

    // Allow only the intended registration fields
    @InitBinder("registrationForm")
    public void configureRegistrationBinding(
            WebDataBinder binder) {

        binder.setAllowedFields(
                "displayName",
                "email",
                "password",
                "confirmPassword");
    }

    // Render the login page
    @GetMapping("/login")
    public String login() {

        return "auth/login";
    }

    // Render the registration page
    @GetMapping("/register")
    public String registerForm(Model model) {

        if (currentUserService
                .findCurrentUser()
                .isPresent()) {

            return "redirect:/dashboard";
        }

        model.addAttribute(
                "registrationForm",
                new RegistrationForm());

        return "auth/register";
    }

    // Register a new account
    @PostMapping("/register")
    public String register(

            @Valid @ModelAttribute("registrationForm")
            RegistrationForm form,

            BindingResult result) {

        if (currentUserService
                .findCurrentUser()
                .isPresent()) {

            return "redirect:/dashboard";
        }

        if (!result.hasErrors()) {

            try {

                registrationService.register(form);

                return "redirect:/login?registered";

            } catch (
                    UserRegistrationService
                        .DuplicateEmailException ex) {

                result.rejectValue(
                        "email",
                        "duplicate",
                        "このメールアドレスは既に登録されています。");

            } catch (DataIntegrityViolationException ex) {

                result.reject(
                        "registrationConflict",
                        "登録できませんでした。メールアドレスを確認してください。");

            } catch (IllegalArgumentException ex) {

                result.reject(
                        "invalid",
                        "登録内容を確認してください。");
            }
        }

        // Never refill password fields after a failed submission
        form.setPassword(null);
        form.setConfirmPassword(null);

        return "auth/register";
    }
}
