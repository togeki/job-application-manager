package com.togeki.jobmanager.user;

import java.util.Locale;

import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserAuthService
        implements UserDetailsService {

    private final UserRepository userRepository;

    public UserAuthService(
            UserRepository userRepository) {

        this.userRepository = userRepository;
    }

    // Authenticate an account by its normalized email address
    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(
            String username) {

        String email = username
                .strip()
                .toLowerCase(Locale.ROOT);

        AppUser account = userRepository
                .findByEmail(email)
                .orElseThrow(() ->
                    new UsernameNotFoundException(
                            "Invalid credentials."));

        return new LoginUser(account);
    }
}
