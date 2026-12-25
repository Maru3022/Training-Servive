package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.Role;
import com.example.training_service.model.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtTokenServiceTest {
    private static final String SECRET = "test-only-jwt-secret-with-at-least-32-bytes";

    private final JwtTokenService tokens = new JwtTokenService(SECRET, 60_000, 120_000, "fitflow-test", "fitflow-api");
    private final SecretKey verificationKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    @Test
    void refreshTokenResolvesUserId() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("athlete")
                .role(Role.ATHLETE)
                .build();

        assertEquals(user.getId(), tokens.parseRefreshToken(tokens.createRefreshToken(user)));
    }

    @Test
    void accessTokenContainsClaimsRequiredByGateway() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("athlete")
                .role(Role.ATHLETE)
                .build();

        Claims claims = Jwts.parser()
                .verifyWith(verificationKey)
                .requireIssuer("fitflow-test")
                .build()
                .parseSignedClaims(tokens.createAccessToken(user))
                .getPayload();

        Date now = new Date();
        assertEquals("fitflow-api", claims.getAudience().stream().findFirst().orElseThrow());
        assertEquals("access", claims.get("type", String.class));
        assertEquals(user.getId().toString(), claims.getSubject());
        assertEquals("ATHLETE", claims.get("role", String.class));
        org.junit.jupiter.api.Assertions.assertNotNull(claims.getIssuedAt());
        org.junit.jupiter.api.Assertions.assertNotNull(claims.getNotBefore());
        org.junit.jupiter.api.Assertions.assertNotNull(claims.getExpiration());
        org.junit.jupiter.api.Assertions.assertTrue(!claims.getNotBefore().after(now));
    }


    private String signedRefreshToken(String audience) {
        var builder = Jwts.builder()
                .issuer("fitflow-test")
                .subject(UUID.randomUUID().toString())
                .claim("type", "refresh")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (audience != null) {
            builder.audience().add(audience).and();
        }
        return builder.signWith(verificationKey).compact();
    }

    @Test
    void refreshTokenRejectsWrongAudience() {
        assertThrows(AuthenticationException.class,
                () -> tokens.parseRefreshToken(signedRefreshToken("another-api")));
    }

    @Test
    void refreshTokenRejectsMissingAudience() {
        assertThrows(AuthenticationException.class,
                () -> tokens.parseRefreshToken(signedRefreshToken(null)));
    }

    @Test
    void accessTokenCannotBeUsedAsRefreshToken() {
        User user = User.builder()
                .id(UUID.randomUUID())
                .username("athlete")
                .role(Role.ATHLETE)
                .build();

        assertThrows(AuthenticationException.class,
                () -> tokens.parseRefreshToken(tokens.createAccessToken(user)));
    }
}
