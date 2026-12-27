package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.RefreshToken;
import com.example.training_service.repository.RefreshTokenRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RefreshTokenServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-10T12:00:00Z");
    private static final UUID USER_ID = UUID.fromString("b1cc8d0c-c2bb-4e21-a3df-777a43725f37");

    @Mock
    private RefreshTokenRepository repository;

    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        service = new RefreshTokenService(repository, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void storesOnlySha256DigestOfRawRefreshToken() {
        String rawToken = "opaque-refresh-token-value";
        service.storeIssuedToken(USER_ID, "refresh-jti", rawToken, NOW.plusSeconds(600));

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        RefreshToken stored = captor.getValue();

        assertEquals(USER_ID, stored.getUserId());
        assertEquals("refresh-jti", stored.getJti());
        assertEquals(RefreshTokenService.sha256Hex(rawToken), stored.getTokenHash());
        assertNotEquals(rawToken, stored.getTokenHash());
        assertEquals(NOW, stored.getCreatedAt());
        assertNull(stored.getRevokedAt());
    }

    @Test
    void rotatesActiveTokenAtomicallyAndStoresReplacementHash() {
        String oldRaw = "old-refresh-token";
        String newRaw = "new-refresh-token";
        RefreshToken old = activeToken("old-jti", oldRaw);
        when(repository.findByJti("old-jti")).thenReturn(Optional.of(old));
        when(repository.markRotatedIfActive("old-jti", NOW, "new-jti")).thenReturn(1);

        service.rotate(USER_ID, "old-jti", oldRaw, "new-jti", newRaw, NOW.plusSeconds(900));

        verify(repository).markRotatedIfActive("old-jti", NOW, "new-jti");
        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());
        assertEquals("new-jti", captor.getValue().getJti());
        assertEquals(RefreshTokenService.sha256Hex(newRaw), captor.getValue().getTokenHash());
    }

    @Test
    void replayOfPreviouslyRotatedTokenRevokesAllActiveSessions() {
        String oldRaw = "previously-rotated-refresh-token";
        RefreshToken old = activeToken("old-jti", oldRaw);
        old.setRevokedAt(NOW.minusSeconds(10));
        old.setReplacedByJti("replacement-jti");
        when(repository.findByJti("old-jti")).thenReturn(Optional.of(old));

        assertThrows(AuthenticationException.class,
                () -> service.rotate(USER_ID, "old-jti", oldRaw,
                        "new-jti", "new-refresh-token", NOW.plusSeconds(900)));

        verify(repository).revokeAllActiveByUserId(USER_ID, NOW);
        verify(repository, never()).save(any(RefreshToken.class));
    }

    @Test
    void concurrentRotationRaceRevokesAllSessionsWhenConditionalUpdateLoses() {
        String raw = "racing-refresh-token";
        when(repository.findByJti("race-jti")).thenReturn(Optional.of(activeToken("race-jti", raw)));
        when(repository.markRotatedIfActive("race-jti", NOW, "new-jti")).thenReturn(0);

        assertThrows(AuthenticationException.class,
                () -> service.rotate(USER_ID, "race-jti", raw,
                        "new-jti", "new-refresh-token", NOW.plusSeconds(900)));

        verify(repository).revokeAllActiveByUserId(USER_ID, NOW);
        verify(repository, never()).save(any(RefreshToken.class));
    }

    @Test
    void singleSessionLogoutRevokesOnlyMatchingToken() {
        String raw = "logout-token";
        when(repository.findByJti("logout-jti")).thenReturn(Optional.of(activeToken("logout-jti", raw)));

        service.revokeOnLogout(USER_ID, "logout-jti", raw, false);

        verify(repository).revokeIfActive("logout-jti", NOW);
        verify(repository, never()).revokeAllActiveByUserId(any(), any());
    }

    @Test
    void logoutAllSessionsRevokesEveryActiveTokenForUser() {
        String raw = "logout-all-token";
        when(repository.findByJti("logout-jti")).thenReturn(Optional.of(activeToken("logout-jti", raw)));

        service.revokeOnLogout(USER_ID, "logout-jti", raw, true);

        verify(repository).revokeAllActiveByUserId(USER_ID, NOW);
        verify(repository, never()).revokeIfActive(anyString(), any());
    }

    @Test
    void rejectsTokenWhenStoredHashDoesNotMatchSuppliedRefreshToken() {
        RefreshToken stored = activeToken("bound-jti", "real-token");
        when(repository.findByJti("bound-jti")).thenReturn(Optional.of(stored));

        assertThrows(AuthenticationException.class,
                () -> service.revokeOnLogout(USER_ID, "bound-jti", "different-token", false));

        verify(repository, never()).revokeIfActive(anyString(), any());
        verify(repository, never()).revokeAllActiveByUserId(any(), any());
    }

    private RefreshToken activeToken(String jti, String rawToken) {
        return RefreshToken.builder()
                .id(UUID.randomUUID())
                .jti(jti)
                .userId(USER_ID)
                .tokenHash(RefreshTokenService.sha256Hex(rawToken))
                .expiresAt(NOW.plusSeconds(3600))
                .createdAt(NOW.minusSeconds(60))
                .build();
    }
}
