package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.RefreshToken;
import com.example.training_service.repository.RefreshTokenRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.UUID;

@Service
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    @Autowired
    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository) {
        this(refreshTokenRepository, Clock.systemUTC());
    }

    RefreshTokenService(RefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Transactional
    public void storeIssuedToken(UUID userId, String jti, String rawToken, Instant expiresAt) {
        if (userId == null || jti == null || jti.isBlank() || rawToken == null || rawToken.isBlank()
                || expiresAt == null || !expiresAt.isAfter(Instant.now(clock))) {
            throw new IllegalArgumentException("Refresh token metadata is invalid");
        }

        RefreshToken entity = RefreshToken.builder()
                .jti(jti)
                .userId(userId)
                .tokenHash(sha256Hex(rawToken))
                .expiresAt(expiresAt)
                .createdAt(Instant.now(clock))
                .build();
        refreshTokenRepository.save(entity);
    }

    @Transactional(noRollbackFor = AuthenticationException.class)
    public void rotate(UUID userId, String oldJti, String oldRawToken,
                       String newJti, String newRawToken, Instant newExpiresAt) {
        RefreshToken existing = requireMatchingToken(userId, oldJti, oldRawToken);
        Instant now = Instant.now(clock);

        if (existing.isRevoked()) {
            if (existing.isRotated()) {
                refreshTokenRepository.revokeAllActiveByUserId(userId, now);
            }
            throw new AuthenticationException("Refresh token has been revoked");
        }
        if (existing.isExpired(now)) {
            throw new AuthenticationException("Invalid or expired refresh token");
        }

        int updated = refreshTokenRepository.markRotatedIfActive(oldJti, now, newJti);
        if (updated == 0) {
            // A concurrent request already rotated this token. Treat it as possible replay
            // and revoke all remaining sessions for this user.
            refreshTokenRepository.revokeAllActiveByUserId(userId, now);
            throw new AuthenticationException("Refresh token has been revoked");
        }

        storeIssuedToken(userId, newJti, newRawToken, newExpiresAt);
    }

    @Transactional
    public void revokeOnLogout(UUID userId, String jti, String rawToken, boolean allSessions) {
        requireMatchingToken(userId, jti, rawToken);
        Instant now = Instant.now(clock);
        if (allSessions) {
            refreshTokenRepository.revokeAllActiveByUserId(userId, now);
        } else {
            // Conditional update makes repeated logout requests safe and idempotent.
            refreshTokenRepository.revokeIfActive(jti, now);
        }
    }

    @Transactional
    public int revokeAllForUser(UUID userId) {
        return refreshTokenRepository.revokeAllActiveByUserId(userId, Instant.now(clock));
    }

    private RefreshToken requireMatchingToken(UUID userId, String jti, String rawToken) {
        if (userId == null || jti == null || jti.isBlank() || rawToken == null || rawToken.isBlank()) {
            throw new AuthenticationException("Invalid or expired refresh token");
        }
        RefreshToken existing = refreshTokenRepository.findByJti(jti)
                .orElseThrow(() -> new AuthenticationException("Invalid or expired refresh token"));
        if (!userId.equals(existing.getUserId())
                || !hashesEqual(existing.getTokenHash(), sha256Hex(rawToken))) {
            throw new AuthenticationException("Invalid or expired refresh token");
        }
        return existing;
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm unavailable", e);
        }
    }

    private static boolean hashesEqual(String storedHash, String suppliedHash) {
        return storedHash != null && MessageDigest.isEqual(
                storedHash.getBytes(StandardCharsets.UTF_8),
                suppliedHash.getBytes(StandardCharsets.UTF_8));
    }
}
