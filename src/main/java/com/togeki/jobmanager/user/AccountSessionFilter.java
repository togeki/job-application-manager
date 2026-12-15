package com.togeki.jobmanager.user;

import java.io.IOException;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;

import org.springframework.web.filter.OncePerRequestFilter;

public class AccountSessionFilter
        extends OncePerRequestFilter {

    private final UserRepository userRepository;

    private final SecurityContextLogoutHandler logoutHandler =
            new SecurityContextLogoutHandler();

    public AccountSessionFilter(
            UserRepository userRepository) {

        this.userRepository = userRepository;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        Authentication authentication =
                SecurityContextHolder
                        .getContext()
                        .getAuthentication();

        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal()
                    instanceof LoginUser loginUser) {

            AppUser account = userRepository
                    .findById(loginUser.getUserId())
                    .orElse(null);

            // Invalidate sessions using outdated credentials
            if (!loginUser.matchesCurrentAccount(account)) {

                logoutHandler.logout(
                        request,
                        response,
                        authentication);

                response.setHeader(
                        "Cache-Control",
                        "no-store");

                response.sendRedirect(
                        request.getContextPath()
                        + "/login?sessionExpired");

                return;
            }

            // Synchronize display names across active sessions
            loginUser.refreshDisplayName(
                    account.getDisplayName());
        }

        filterChain.doFilter(request, response);
    }
}
