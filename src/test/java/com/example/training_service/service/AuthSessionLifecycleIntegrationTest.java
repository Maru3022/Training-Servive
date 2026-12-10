package com.example.training_service.service;

import com.example.training_service.dto.auth.AuthResponse;
import com.example.training_service.dto.auth.LoginRequest;
import com.example.training_service.dto.auth.RegisterRequest;
import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.RefreshToken;
import com.example.training_service.outbox.OutboxEventRepository;
import com.example.training_service.repository.RefreshTokenRepository;
import com.example.training_service.repository.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:auth_lifecycle;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.jdbc.time_zone=UTC",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false"
})
@Import({
        AuthSessionLifecycleIntegrationTest.Config.class,
        RefreshTokenService.class,
        UserService.class,
        AuthService.class
})
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class AuthSessionLifecycleIntegrationTest {
    private static final String JWT_SECRET = "test-only-jwt-secret-with-at-least-32-bytes";

    @Autowired private AuthService authService;
    @Autowired private UserService userService;
    @Autowired private JwtTokenService jwtTokenService;
    @Autowired private RefreshTokenRepository refreshTokenRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private OutboxEventRepository outboxEventRepository;

    @BeforeEach
    void cleanDatabase() {
        refreshTokenRepository.deleteAll();
        outboxEventRepository.deleteAll();
        userRepository.deleteAll();
    }

    @Test
    void registrationStoresOnlyHashAndRefreshRotatesPersistedSession() {
        AuthResponse registered = authService.register(
                new RegisterRequest("alice", "alice@fitflow.local", "Alice Fit", "Password123!"));

        List<RefreshToken> initial = refreshTokenRepository.findAllByUserId(registered.user().getId());
        assertEquals(1, initial.size());
        assertNotEquals(registered.refreshToken(), initial.get(0).getTokenHash());
        assertEquals(64, initial.get(0).getTokenHash().length());

        AuthResponse rotated = authService.refresh(registered.refreshToken());
        assertNotEquals(registered.refreshToken(), rotated.refreshToken());

        List<RefreshToken> afterRotation = refreshTokenRepository.findAllByUserId(registered.user().getId());
        assertEquals(2, afterRotation.size());
        RefreshToken oldToken = refreshTokenRepository.findByJti(initial.get(0).getJti()).orElseThrow();
        String newJti = jwtTokenService.parseRefreshTokenDetails(rotated.refreshToken()).jti();
        assertTrue(oldToken.isRevoked());
        assertEquals(newJti, oldToken.getReplacedByJti());
        assertFalse(refreshTokenRepository.findByJti(newJti).orElseThrow().isRevoked());
    }

    @Test
    void replayOfRotatedTokenRevokesAllSessionsAndCommitsRevocation() {
        AuthResponse first = authService.register(
                new RegisterRequest("bob", "bob@fitflow.local", "Bob Fit", "Password123!"));
        AuthResponse second = authService.login(new LoginRequest("bob", "Password123!"));
        AuthResponse firstRotated = authService.refresh(first.refreshToken());

        assertThrows(AuthenticationException.class, () -> authService.refresh(first.refreshToken()));

        List<RefreshToken> all = refreshTokenRepository.findAllByUserId(first.user().getId());
        assertEquals(3, all.size());
        assertTrue(all.stream().allMatch(RefreshToken::isRevoked));
        assertThrows(AuthenticationException.class, () -> authService.refresh(firstRotated.refreshToken()));
        assertThrows(AuthenticationException.class, () -> authService.refresh(second.refreshToken()));
    }

    @Test
    void logoutRevokesOnlyOneSessionAndIsIdempotent() {
        AuthResponse first = authService.register(
                new RegisterRequest("carol", "carol@fitflow.local", "Carol Fit", "Password123!"));
        AuthResponse second = authService.login(new LoginRequest("carol", "Password123!"));

        authService.logout(first.refreshToken(), false);
        assertDoesNotThrow(() -> authService.logout(first.refreshToken(), false));
        assertThrows(AuthenticationException.class, () -> authService.refresh(first.refreshToken()));
        assertNotNull(authService.refresh(second.refreshToken()).refreshToken());
    }

    @Test
    void logoutAllSessionsRevokesEverySession() {
        AuthResponse first = authService.register(
                new RegisterRequest("dave", "dave@fitflow.local", "Dave Fit", "Password123!"));
        AuthResponse second = authService.login(new LoginRequest("dave", "Password123!"));

        authService.logout(first.refreshToken(), true);

        assertThrows(AuthenticationException.class, () -> authService.refresh(first.refreshToken()));
        assertThrows(AuthenticationException.class, () -> authService.refresh(second.refreshToken()));
    }

    @Test
    void deactivatingUserRevokesEveryRefreshSession() {
        AuthResponse session = authService.register(
                new RegisterRequest("eve", "eve@fitflow.local", "Eve Fit", "Password123!"));

        userService.softDelete(session.user().getId());

        List<RefreshToken> stored = refreshTokenRepository.findAllByUserId(session.user().getId());
        assertEquals(1, stored.size());
        assertTrue(stored.get(0).isRevoked());
        assertThrows(AuthenticationException.class, () -> authService.refresh(session.refreshToken()));
    }

    @TestConfiguration
    @EnableJpaAuditing
    static class Config {
        @Bean
        PasswordEncoder passwordEncoder() {
            return new BCryptPasswordEncoder(4);
        }

        @Bean
        JwtTokenService jwtTokenService() {
            return new JwtTokenService(JWT_SECRET, 60_000, 600_000,
                    "fitflow", "fitflow-api", "fitflow-auth");
        }

        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }
}
