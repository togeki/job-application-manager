package com.togeki.jobmanager.user;

import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class CurrentUserModelAdvice {

    private final CurrentUserService currentUserService;

    public CurrentUserModelAdvice(
            CurrentUserService currentUserService) {

        this.currentUserService = currentUserService;
    }

    // Make the display name available to shared templates
    @ModelAttribute("currentUserDisplayName")
    public String currentUserDisplayName() {

        return currentUserService
                .findCurrentUser()
                .map(LoginUser::getDisplayName)
                .orElse(null);
    }
}
