package com.togeki.jobmanager.user;

import java.nio.charset.StandardCharsets;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

import java.util.List;
import java.util.Objects;

import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.User;

public class LoginUser extends User {

    private static final long serialVersionUID = 1L;

    private final Long userId;

    private volatile String displayName;

    // A session marker derived from the stored BCrypt hash
    private final byte[] credentialFingerprint;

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

        this.credentialFingerprint =
                fingerprint(account.getPasswordHash());
    }

    public Long getUserId() {

        return userId;
    }

    public String getDisplayName() {

        return displayName;
    }

    // Check whether this session still uses the current credentials
    boolean matchesCurrentAccount(AppUser account) {

        return account != null
                && userId.equals(account.getId())
                && getUsername().equals(account.getEmail())
                && getAuthorities().size() == 1
                && getAuthorities().contains(
                    new SimpleGrantedAuthority(
                        "ROLE_" + account.getRole()))
                && credentialFingerprint != null
                && MessageDigest.isEqual(
                    credentialFingerprint,
                    fingerprint(account.getPasswordHash()));
    }

    // Refresh only non-sensitive account information
    void refreshDisplayName(String displayName) {

        this.displayName =
                Objects.requireNonNull(displayName);
    }

    private static byte[] fingerprint(String passwordHash) {

        try {

            return MessageDigest
                    .getInstance("SHA-256")
                    .digest(passwordHash.getBytes(
                        StandardCharsets.UTF_8));

        } catch (NoSuchAlgorithmException ex) {

            throw new IllegalStateException(
                    "SHA-256 is unavailable.",
                    ex);
        }
    }
}
