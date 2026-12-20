package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.LoginRequest;
import com.growfin.task_management_api.dto.response.LoginResponse;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.exception.InvalidCredentialsException;
import com.growfin.task_management_api.repository.UserRepository;
import com.growfin.task_management_api.security.TokenService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock
    private UserRepository users;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TokenService tokenService;

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(users, passwordEncoder, tokenService);
    }

    @Test
    void correctPasswordReturnsASignedToken() {
        // ARRANGE: user 1 exists, the password matches its hash, and the token service signs "signed-token".
        when(users.findByEmailIgnoreCase("gideon@gmail.com")).thenReturn(Optional.of(gideon("stored-hash")));
        when(passwordEncoder.matches("right-password", "stored-hash")).thenReturn(true);
        when(tokenService.createToken(1L)).thenReturn("signed-token");

        // ACT: the username has spaces around it, as a user might type it.
        LoginResponse response = service.login(new LoginRequest("  gideon@gmail.com  ", "right-password"));

        // ASSERT: a Bearer token for user 1 that lasts 15 minutes (900 seconds).
        assertEquals("signed-token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900, response.expiresIn());
    }

    @Test
    void wrongPasswordIsRefused() {
        when(users.findByEmailIgnoreCase("gideon@gmail.com")).thenReturn(Optional.of(gideon("stored-hash")));
        when(passwordEncoder.matches("wrong-password", "stored-hash")).thenReturn(false);

        assertThrows(InvalidCredentialsException.class,
                () -> service.login(new LoginRequest("gideon@gmail.com", "wrong-password")));

        verify(tokenService, never()).createToken(any());
    }

    @Test
    void unknownUsernameIsRefused() {
        when(users.findByEmailIgnoreCase("nobody@gmail.com")).thenReturn(Optional.empty());

        assertThrows(InvalidCredentialsException.class,
                () -> service.login(new LoginRequest("nobody@gmail.com", "any-password")));

        verifyNoInteractions(passwordEncoder, tokenService);
    }

    // Users created before login existed have no password hash, so no password can match.
    @Test
    void userWithoutAPasswordIsRefused() {
        when(users.findByEmailIgnoreCase("gideon@gmail.com")).thenReturn(Optional.of(gideon(null)));

        assertThrows(InvalidCredentialsException.class,
                () -> service.login(new LoginRequest("gideon@gmail.com", "any-password")));

        verifyNoInteractions(passwordEncoder, tokenService);
    }

    private User gideon(String passwordHash) {
        User user = new User();
        user.setId(1L);
        user.setEmail("gideon@gmail.com");
        user.setPasswordHash(passwordHash);
        return user;
    }
}
