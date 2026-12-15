package com.togeki.jobmanager.user;

import java.time.LocalDateTime;
import java.time.ZoneId;

import jakarta.persistence.*;

@Entity
@Table(name = "users")
public class AppUser {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 254)
    private String email;

    @Column(name = "password_hash",
            nullable = false,
            length = 255)
    private String passwordHash;

    @Column(name = "display_name",
            nullable = false,
            length = 100)
    private String displayName;

    @Column(nullable = false, length = 30)
    private String role = "USER";

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    protected AppUser() {
    }

    // Create a user account
    public AppUser(
            String email,
            String passwordHash,
            String displayName) {

        this.email = email;
        this.passwordHash = passwordHash;
        this.displayName = displayName;
    }

    @PrePersist
    protected void onCreate() {

        if (createdAt == null) {

            createdAt = LocalDateTime.now(
                    ZoneId.of("Asia/Tokyo"));
        }
    }

    public Long getId() {
        return id;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getRole() {
        return role;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
    
    // Update the account's private display name
    void changeDisplayName(String displayName) {

        this.displayName =
                java.util.Objects.requireNonNull(displayName);
    }

    // Replace the password with a newly encoded hash
    void changePasswordHash(String passwordHash) {

        this.passwordHash =
                java.util.Objects.requireNonNull(passwordHash);
    }

}
