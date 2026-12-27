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
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {
    private static final String SECRET = "test-only-jwt-secret-with-at-least-32-bytes";
    private static final String ISSUER = "fitflow-test";
    private static final String ACCESS_AUDIENCE = "fitflow-api";
    private static final String REFRESH_AUDIENCE = "fitflow-auth";

    private final SecretKey verificationKey = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private final JwtTokenService tokens = new JwtTokenService(
            SECRET, 60_000, 120_000, ISSUER, ACCESS_AUDIENCE, REFRESH_AUDIENCE);

    @Test
    void refreshTokenResolvesUserIdAndHasSeparateAudience() {
        User user = user();

        String token = tokens.createRefreshToken(user);
        Claims claims = parse(token);

        assertEquals(user.getId(), tokens.parseRefreshToken(token));
        assertEquals(REFRESH_AUDIENCE, claims.getAudience().stream().findFirst().orElseThrow());
        assertEquals("refresh", claims.get("type", String.class));
        assertNotNull(claims.getId());
        assertNotNull(claims.getNotBefore());
    }

    @Test
    void issuedRefreshTokenContainsVerifiableMetadata() {
        User user = user();

        JwtTokenService.IssuedRefreshToken first = tokens.issueRefreshToken(user);
        JwtTokenService.IssuedRefreshToken second = tokens.issueRefreshToken(user);

        assertNotEquals(first.jti(), second.jti());
        assertNotEquals(first.token(), second.token());

        JwtTokenService.ParsedRefreshToken parsed = tokens.parseRefreshTokenDetails(first.token());
        assertEquals(user.getId(), parsed.userId());
        assertEquals(first.jti(), parsed.jti());
        assertEquals(first.expiresAt(), parsed.expiresAt());
    }

    @Test
    void accessTokenContainsClaimsRequiredByGateway() {
        User user = user();
        Claims claims = parse(tokens.createAccessToken(user));

        assertEquals(ACCESS_AUDIENCE, claims.getAudience().stream().findFirst().orElseThrow());
        assertEquals("access", claims.get("type", String.class));
        assertEquals(user.getId().toString(), claims.getSubject());
        assertEquals("ATHLETE", claims.get("role", String.class));
        assertNotNull(claims.getIssuedAt());
        assertNotNull(claims.getNotBefore());
        assertNotNull(claims.getExpiration());
        assertFalse(claims.getNotBefore().after(new Date()));
        assertNotNull(claims.getId());
    }

    @Test
    void accessTokenCannotBeUsedAsRefreshToken() {
        assertThrows(AuthenticationException.class,
                () -> tokens.parseRefreshToken(tokens.createAccessToken(user())));
    }

    @Test
    void refreshParserRejectsWrongAudienceAndMissingJti() {
        Instant now = Instant.now();
        String wrongAudience = Jwts.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .id(UUID.randomUUID().toString())
                .claim("aud", ACCESS_AUDIENCE)
                .claim("type", "refresh")
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.minusSeconds(1)))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(verificationKey)
                .compact();
        String missingJti = Jwts.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .claim("aud", REFRESH_AUDIENCE)
                .claim("type", "refresh")
                .issuedAt(Date.from(now))
                .notBefore(Date.from(now.minusSeconds(1)))
                .expiration(Date.from(now.plusSeconds(60)))
                .signWith(verificationKey)
                .compact();

        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(wrongAudience));
        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(missingJti));
    }

    @Test
    void refreshParserRejectsExpiredToken() {
        Instant now = Instant.now();
        String expired = Jwts.builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .id(UUID.randomUUID().toString())
                .claim("aud", REFRESH_AUDIENCE)
                .claim("type", "refresh")
                .issuedAt(Date.from(now.minusSeconds(120)))
                .notBefore(Date.from(now.minusSeconds(120)))
                .expiration(Date.from(now.minusSeconds(60)))
                .signWith(verificationKey)
                .compact();

        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(expired));
    }

    private Claims parse(String token) {
        return Jwts.parser()
                .verifyWith(verificationKey)
                .requireIssuer(ISSUER)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private static User user() {
        return User.builder()
                .id(UUID.randomUUID())
                .username("athlete")
                .role(Role.ATHLETE)
                .build();
    }
    @Test
    void rejectsEncryptedJwtInsteadOfParsingJwePayload() {
        String jweHeader = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"RSA-OAEP\",\"enc\":\"A256GCM\",\"zip\":\"DEF\"}"
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
        String compactJwe = jweHeader + "..AA.AA.AA";
        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshToken(compactJwe));
    }

}
