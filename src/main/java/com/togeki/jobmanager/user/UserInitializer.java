package com.togeki.jobmanager.user;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class UserInitializer
        implements ApplicationRunner {

    private static final Logger log =
            LoggerFactory.getLogger(
                    UserInitializer.class);

    private final UserRepository userRepository;

    private final PasswordEncoder passwordEncoder;

    private final String initialEmail;

    private final String initialPassword;

    public UserInitializer(

            UserRepository userRepository,

            PasswordEncoder passwordEncoder,

            @Value("${JOBMANAGER_BOOTSTRAP_EMAIL:}")
            String initialEmail,

            @Value("${JOBMANAGER_BOOTSTRAP_PASSWORD:}")
            String initialPassword) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.initialEmail = initialEmail;
        this.initialPassword = initialPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        long userCount = userRepository.count();

        // Prevent multiple accounts before ownership checks
        if (userCount > 1) {

            throw new IllegalStateException(
                "Multiple accounts are not allowed "
                + "until data isolation is implemented.");
        }

        // Do not overwrite an existing account
        if (userCount == 1) {

            log.info("User account already initialized.");

            return;
        }

        String email = initialEmail
                .strip()
                .toLowerCase(Locale.ROOT);

        if (email.length() > 254
                || !email.matches(
                    "^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {

            throw new IllegalStateException(
                "A valid bootstrap email is required.");
        }

        int passwordBytes = initialPassword
                .getBytes(StandardCharsets.UTF_8)
                .length;

        if (initialPassword.length() < 12
                || passwordBytes > 72
                || initialPassword.isBlank()) {

            throw new IllegalStateException(
                "Bootstrap password must contain "
                + "at least 12 characters "
                + "and no more than 72 UTF-8 bytes.");
        }

        String passwordHash =
                passwordEncoder.encode(
                        initialPassword);

        AppUser account = new AppUser(
                email,
                passwordHash,
                "ユーザー"
        );

        userRepository.save(account);

        log.info("Initial user account created.");

    }
}
