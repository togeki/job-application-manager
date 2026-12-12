package com.togeki.jobmanager.user;

import java.util.Optional;

import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

@Service
public class CurrentUserService {

    // Return the current authenticated user, if available
    public Optional<LoginUser> findCurrentUser() {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication == null
                || !authentication.isAuthenticated()) {

            return Optional.empty();
        }

        if (authentication.getPrincipal()
                instanceof LoginUser loginUser) {

            return Optional.of(loginUser);
        }

        return Optional.empty();
    }

    // Require a valid authenticated user
    public LoginUser requireCurrentUser() {

        return findCurrentUser()
                .orElseThrow(() ->
                    new AuthenticationCredentialsNotFoundException(
                            "Authentication required."));
    }

    // Return the authenticated user's database ID
    public Long requireUserId() {

        return requireCurrentUser().getUserId();
    }

    // Return the authenticated user's email
    public String requireEmail() {

        return requireCurrentUser().getUsername();
    }

    // Return the authenticated user's display name
    public String requireDisplayName() {

        return requireCurrentUser().getDisplayName();
    }
}
