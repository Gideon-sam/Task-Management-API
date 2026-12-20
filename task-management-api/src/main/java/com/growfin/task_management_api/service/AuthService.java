package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.LoginRequest;
import com.growfin.task_management_api.dto.response.LoginResponse;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.exception.InvalidCredentialsException;
import com.growfin.task_management_api.repository.UserRepository;
import com.growfin.task_management_api.security.TokenService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AuthService {
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final TokenService tokenService;

    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, TokenService tokenService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.tokenService = tokenService;
    }

    public LoginResponse login(LoginRequest request) {
        // The same answer for an unknown email and a wrong password, so callers cannot guess which emails exist.
        User user = userRepository.findByEmailIgnoreCase(request.username().strip())
                .filter(found -> passwordMatches(request.password(), found))
                .orElseThrow(() -> new InvalidCredentialsException("Invalid username or password"));
        String token = tokenService.createToken(user.getId());
        return new LoginResponse(token, "Bearer", TokenService.TOKEN_LIFETIME.toSeconds());
    }

    // Users created before passwords existed have no hash, so they cannot log in.
    private boolean passwordMatches(String password, User user) {
        return user.getPasswordHash() != null && passwordEncoder.matches(password, user.getPasswordHash());
    }
}
