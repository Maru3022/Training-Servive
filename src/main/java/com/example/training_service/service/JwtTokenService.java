package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtTokenService {
    private final SecretKey signingKey;
    private final long accessExpirationMs;
    private final long refreshExpirationMs;
    private final String issuer;
    private final String accessAudience;
    private final String refreshAudience;

    public JwtTokenService(
            @Value("${auth.jwt.secret}") String secret,
            @Value("${auth.jwt.access-expiration-ms}") long accessExpirationMs,
            @Value("${auth.jwt.refresh-expiration-ms}") long refreshExpirationMs,
            @Value("${auth.jwt.issuer}") String issuer,
            @Value("${auth.jwt.access-audience:fitflow-api}") String accessAudience,
            @Value("${auth.jwt.refresh-audience:fitflow-auth}") String refreshAudience) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 bytes");
        }
        if (accessExpirationMs <= 0 || refreshExpirationMs <= 0) {
            throw new IllegalStateException("JWT access and refresh lifetimes must be positive");
        }
        if (issuer == null || issuer.isBlank()
                || accessAudience == null || accessAudience.isBlank()
                || refreshAudience == null || refreshAudience.isBlank()
                || accessAudience.equals(refreshAudience)) {
            throw new IllegalStateException("JWT issuer and distinct audiences must be configured");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.accessExpirationMs = accessExpirationMs;
        this.refreshExpirationMs = refreshExpirationMs;
        this.issuer = issuer;
        this.accessAudience = accessAudience;
        this.refreshAudience = refreshAudience;
    }

    public String createAccessToken(User user) {
        return createToken(user, "access", accessExpirationMs, UUID.randomUUID().toString(), Instant.now());
    }

    public String createRefreshToken(User user) {
        return issueRefreshToken(user).token();
    }

    public IssuedRefreshToken issueRefreshToken(User user) {
        Instant now = Instant.now();
        String jti = UUID.randomUUID().toString();
        Instant expiresAt = now.plusMillis(refreshExpirationMs).truncatedTo(ChronoUnit.SECONDS);
        String token = createToken(user, "refresh", refreshExpirationMs, jti, now);
        return new IssuedRefreshToken(token, jti, expiresAt);
    }

    public UUID parseRefreshToken(String token) {
        return parseRefreshTokenDetails(token).userId();
    }

    public ParsedRefreshToken parseRefreshTokenDetails(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(signingKey)
                    .requireIssuer(issuer)
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            if (!"refresh".equals(claims.get("type", String.class))
                    || claims.getAudience() == null
                    || !claims.getAudience().contains(refreshAudience)
                    || claims.getNotBefore() == null
                    || claims.getExpiration() == null) {
                throw new AuthenticationException("Invalid refresh token");
            }

            String jti = claims.getId();
            if (jti == null || jti.isBlank()) {
                throw new AuthenticationException("Invalid refresh token");
            }

            UUID userId = UUID.fromString(claims.getSubject());
            return new ParsedRefreshToken(userId, jti, claims.getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException exception) {
            throw new AuthenticationException("Invalid or expired refresh token");
        }
    }

    public long getAccessExpirationSeconds() {
        return accessExpirationMs / 1000;
    }

    private String createToken(User user, String type, long lifetimeMs, String jti, Instant issuedAt) {
        String audience = "access".equals(type) ? accessAudience : refreshAudience;
        return Jwts.builder()
                .id(jti)
                .issuer(issuer)
                .subject(user.getId().toString())
                .claim("aud", audience)
                .notBefore(Date.from(issuedAt.minusSeconds(1)))
                .claim("username", user.getUsername())
                .claim("role", user.getRole().name())
                .claim("type", type)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(issuedAt.plusMillis(lifetimeMs).truncatedTo(ChronoUnit.SECONDS)))
                .signWith(signingKey)
                .compact();
    }

    public record IssuedRefreshToken(String token, String jti, Instant expiresAt) {
    }

    public record ParsedRefreshToken(UUID userId, String jti, Instant expiresAt) {
    }
}
