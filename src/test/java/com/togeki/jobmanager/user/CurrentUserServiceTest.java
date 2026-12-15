package com.togeki.jobmanager.user;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.*;

class CurrentUserServiceTest {

    private final CurrentUserService currentUserService =
            new CurrentUserService();

    @AfterEach
    void clearSecurityContext() {

        SecurityContextHolder.clearContext();
    }

    // Create a test principal without connecting to MySQL
    private LoginUser createLoginUser() {

        AppUser account = new AppUser(
                "test@example.com",
                "test-password-hash",
                "テストユーザー"
        );

        ReflectionTestUtils.setField(
                account, "id", 42L);

        return new LoginUser(account);
    }

    @Test
    void returnsAuthenticatedUserInformation() {

        LoginUser loginUser = createLoginUser();

        var authentication =
                UsernamePasswordAuthenticationToken
                        .authenticated(
                            loginUser,
                            null,
                            loginUser.getAuthorities());

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        assertEquals(
                42L,
                currentUserService.requireUserId());

        assertEquals(
                "test@example.com",
                currentUserService.requireEmail());

        assertEquals(
                "テストユーザー",
                currentUserService.requireDisplayName());
    }

    @Test
    void rejectsMissingAuthentication() {

        SecurityContextHolder.clearContext();

        assertTrue(
                currentUserService
                        .findCurrentUser()
                        .isEmpty());

        assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> currentUserService.requireUserId());
    }

    @Test
    void rejectsAnonymousAuthentication() {

        var authentication =
                new AnonymousAuthenticationToken(
                    "test-key",
                    "anonymousUser",
                    List.of(
                        new SimpleGrantedAuthority(
                                "ROLE_ANONYMOUS"))
                );

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> currentUserService.requireUserId());
    }

    @Test
    void rejectsUnauthenticatedPrincipal() {

        LoginUser loginUser = createLoginUser();

        var authentication =
                UsernamePasswordAuthenticationToken
                        .unauthenticated(
                            loginUser, "test-password");

        SecurityContextHolder.getContext()
                .setAuthentication(authentication);

        assertThrows(
                AuthenticationCredentialsNotFoundException.class,
                () -> currentUserService.requireUserId());
    }

    @Test
    void erasesPasswordWithoutLosingUserIdentity() {

        LoginUser loginUser = createLoginUser();

        loginUser.eraseCredentials();

        assertNull(loginUser.getPassword());

        assertEquals(42L, loginUser.getUserId());

        assertEquals(
                "テストユーザー",
                loginUser.getDisplayName());
    }

    
    @Test
    void refreshesDisplayNameWithoutInvalidatingSession() {

        AppUser account = new AppUser(
                "test@example.com",
                "test-password-hash",
                "Original display name");

        ReflectionTestUtils.setField(
                account,
                "id",
                42L);

        LoginUser principal =
                new LoginUser(account);

        // Simulate Spring Security erasing login credentials
        principal.eraseCredentials();

        assertNull(principal.getPassword());

        assertTrue(
                principal.matchesCurrentAccount(account));

        account.changeDisplayName(
                "新しい表示名");

        // Display name updates must not invalidate authentication
        assertTrue(
                principal.matchesCurrentAccount(account));

        principal.refreshDisplayName(
                account.getDisplayName());

        assertEquals(
                "新しい表示名",
                principal.getDisplayName());

        assertEquals(
                42L,
                principal.getUserId());

        assertNull(principal.getPassword());
    }


    @Test
    void invalidatesSessionWhenAccountCredentialsChange() {

        AppUser account = new AppUser(
                "test@example.com",
                "original-password-hash",
                "Test user");

        ReflectionTestUtils.setField(
                account,
                "id",
                42L);

        LoginUser oldPrincipal =
                new LoginUser(account);

        oldPrincipal.eraseCredentials();

        assertTrue(
                oldPrincipal.matchesCurrentAccount(account));

        account.changePasswordHash(
                "updated-password-hash");

        assertFalse(
                oldPrincipal.matchesCurrentAccount(account));

        LoginUser newPrincipal =
                new LoginUser(account);

        newPrincipal.eraseCredentials();

        assertTrue(
                newPrincipal.matchesCurrentAccount(account));

        assertFalse(
                newPrincipal.matchesCurrentAccount(null));

        ReflectionTestUtils.setField(
                account,
                "id",
                99L);

        assertFalse(
                newPrincipal.matchesCurrentAccount(account));
    }

}
