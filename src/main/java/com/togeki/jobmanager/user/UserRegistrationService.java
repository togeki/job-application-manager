package com.togeki.jobmanager.user;

import jakarta.validation.Validator;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserRegistrationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Validator validator;

    public UserRegistrationService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            Validator validator) {

        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.validator = validator;
    }

    // Register a new standard user account
    @Transactional
    public void register(RegistrationForm form) {

        // Validate registration data at the service boundary
        if (form == null
                || !validator.validate(form).isEmpty()) {

            throw new IllegalArgumentException(
                    "Invalid registration information.");
        }

        String email = form.getEmail();

        // Reject an already registered email address
        if (userRepository.existsByEmail(email)) {

            throw new DuplicateEmailException();
        }

        // Store only the BCrypt password hash
        String passwordHash =
                passwordEncoder.encode(
                        form.getPassword());

        AppUser account = new AppUser(
                email,
                passwordHash,
                form.getDisplayName());

        // Flush immediately so database constraints are checked
        userRepository.saveAndFlush(account);
    }

    // Indicate that the email address is already registered
    public static class DuplicateEmailException
            extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public DuplicateEmailException() {

            super("Email address is already registered.");
        }
    }
}
