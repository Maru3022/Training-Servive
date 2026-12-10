package com.example.training_service.service;

import com.example.training_service.dto.auth.AuthResponse;
import com.example.training_service.dto.auth.LoginRequest;
import com.example.training_service.dto.auth.RegisterRequest;
import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.User;
import com.example.training_service.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private final UserRepository userRepository;
    private final UserService userService;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;

    public AuthService(UserRepository userRepository, UserService userService,
                       PasswordEncoder passwordEncoder, JwtTokenService jwtTokenService,
                       RefreshTokenService refreshTokenService) {
        this.userRepository = userRepository;
        this.userService = userService;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        User user = userService.registerUser(request, passwordEncoder.encode(request.password()));
        return issueSessionResponse(user);
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        User user = userRepository.findByUsernameIgnoreCaseOrEmailIgnoreCase(request.login(), request.login())
                .orElseThrow(() -> new AuthenticationException("Invalid login or password"));
        if (!user.isActive() || user.getPasswordHash() == null
                || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new AuthenticationException("Invalid login or password");
        }
        return issueSessionResponse(user);
    }

    @Transactional(noRollbackFor = AuthenticationException.class)
    public AuthResponse refresh(String refreshToken) {
        JwtTokenService.ParsedRefreshToken parsed = jwtTokenService.parseRefreshTokenDetails(refreshToken);
        User user = userRepository.findById(parsed.userId())
                .filter(User::isActive)
                .orElse(null);
        if (user == null) {
            refreshTokenService.revokeAllForUser(parsed.userId());
            throw new AuthenticationException("User is inactive or no longer exists");
        }

        JwtTokenService.IssuedRefreshToken next = jwtTokenService.issueRefreshToken(user);
        refreshTokenService.rotate(
                user.getId(),
                parsed.jti(),
                refreshToken,
                next.jti(),
                next.token(),
                next.expiresAt());
        return responseFor(user, next.token());
    }

    @Transactional
    public void logout(String refreshToken, boolean allSessions) {
        JwtTokenService.ParsedRefreshToken parsed = jwtTokenService.parseRefreshTokenDetails(refreshToken);
        refreshTokenService.revokeOnLogout(parsed.userId(), parsed.jti(), refreshToken, allSessions);
    }

    private AuthResponse issueSessionResponse(User user) {
        JwtTokenService.IssuedRefreshToken refreshToken = jwtTokenService.issueRefreshToken(user);
        refreshTokenService.storeIssuedToken(
                user.getId(),
                refreshToken.jti(),
                refreshToken.token(),
                refreshToken.expiresAt());
        return responseFor(user, refreshToken.token());
    }

    private AuthResponse responseFor(User user, String refreshToken) {
        return new AuthResponse(
                "Bearer",
                jwtTokenService.createAccessToken(user),
                jwtTokenService.getAccessExpirationSeconds(),
                refreshToken,
                userService.toDTO(user));
    }
}
