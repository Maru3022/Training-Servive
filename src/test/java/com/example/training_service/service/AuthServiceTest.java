package com.example.training_service.service;

import com.example.training_service.dto.UserDTO;
import com.example.training_service.dto.auth.AuthResponse;
import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.Role;
import com.example.training_service.model.User;
import com.example.training_service.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    private static final UUID USER_ID = UUID.fromString("b1cc8d0c-c2bb-4e21-a3df-777a43725f37");

    @Mock private UserRepository userRepository;
    @Mock private UserService userService;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenService jwtTokenService;
    @Mock private RefreshTokenService refreshTokenService;

    private AuthService authService;
    private User user;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, userService, passwordEncoder,
                jwtTokenService, refreshTokenService);
        user = User.builder()
                .id(USER_ID)
                .username("athlete")
                .email("athlete@example.test")
                .fullName("Test Athlete")
                .role(Role.ATHLETE)
                .active(true)
                .build();
        lenient().when(userService.toDTO(user)).thenReturn(UserDTO.builder().id(USER_ID).username("athlete").build());
        lenient().when(jwtTokenService.createAccessToken(user)).thenReturn("new-access-token");
        lenient().when(jwtTokenService.getAccessExpirationSeconds()).thenReturn(900L);
    }

    @Test
    void refreshRotatesPersistedSessionAndReturnsReplacementRefreshToken() {
        String oldToken = "old-refresh-token";
        JwtTokenService.ParsedRefreshToken parsed =
                new JwtTokenService.ParsedRefreshToken(USER_ID, "old-jti", Instant.parse("2026-12-11T00:00:00Z"));
        JwtTokenService.IssuedRefreshToken next =
                new JwtTokenService.IssuedRefreshToken("new-refresh-token", "new-jti",
                        Instant.parse("2026-12-18T00:00:00Z"));
        when(jwtTokenService.parseRefreshTokenDetails(oldToken)).thenReturn(parsed);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));
        when(jwtTokenService.issueRefreshToken(user)).thenReturn(next);

        AuthResponse response = authService.refresh(oldToken);

        assertEquals("new-access-token", response.accessToken());
        assertEquals("new-refresh-token", response.refreshToken());
        verify(refreshTokenService).rotate(USER_ID, "old-jti", oldToken,
                "new-jti", "new-refresh-token", next.expiresAt());
    }

    @Test
    void refreshRevokesSessionsWhenAccountIsInactive() {
        String oldToken = "old-refresh-token";
        when(jwtTokenService.parseRefreshTokenDetails(oldToken)).thenReturn(
                new JwtTokenService.ParsedRefreshToken(USER_ID, "old-jti", Instant.now()));
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThrows(AuthenticationException.class, () -> authService.refresh(oldToken));
        verify(refreshTokenService).revokeAllForUser(USER_ID);
        verify(jwtTokenService, never()).issueRefreshToken(any());
    }

    @Test
    void logoutRevokesOnlyThePresentedSession() {
        String token = "refresh-token";
        when(jwtTokenService.parseRefreshTokenDetails(token)).thenReturn(
                new JwtTokenService.ParsedRefreshToken(USER_ID, "session-jti", Instant.now()));

        authService.logout(token, false);

        verify(refreshTokenService).revokeOnLogout(USER_ID, "session-jti", token, false);
    }

    @Test
    void logoutCanRevokeAllSessionsForTheUser() {
        String token = "refresh-token";
        when(jwtTokenService.parseRefreshTokenDetails(token)).thenReturn(
                new JwtTokenService.ParsedRefreshToken(USER_ID, "session-jti", Instant.now()));

        authService.logout(token, true);

        verify(refreshTokenService).revokeOnLogout(USER_ID, "session-jti", token, true);
    }
}
