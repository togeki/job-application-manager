package com.togeki.jobmanager.user;

import java.util.List;
import java.util.Objects;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

public class LoginUser extends User {

    private static final long serialVersionUID = 1L;

    private final Long userId;

    private final String displayName;

    // Convert a database account into an authenticated principal
    public LoginUser(AppUser account) {

        super(
            account.getEmail(),
            account.getPasswordHash(),
            List.of(
                new SimpleGrantedAuthority(
                    "ROLE_" + account.getRole())
            )
        );

        this.userId = Objects.requireNonNull(
                account.getId());

        this.displayName = account.getDisplayName();
    }

    public Long getUserId() {

        return userId;
    }

    public String getDisplayName() {

        return displayName;
    }
}
