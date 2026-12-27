package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.Role;
import com.example.training_service.model.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class JwtTokenServiceTest {
    private static final String SECRET = "test-only-jwt-secret-with-at-least-32-bytes";
    private static final String ISSUER = "fitflow-test";
    private static final String ACCESS_AUDIENCE = "fitflow-api";
    private static final String REFRESH_AUDIENCE = "fitflow-auth";

    private final JwtTokenService tokens = new JwtTokenService(
            SECRET, 60_000, 120_000, ISSUER, ACCESS_AUDIENCE, REFRESH_AUDIENCE);

    @Test
    void refreshTokenResolvesUserIdAndHasSeparateAudience() throws Exception {
        User user = user();

        String token = tokens.createRefreshToken(user);
        JWTClaimsSet claims = parse(token);

        assertEquals(user.getId(), tokens.parseRefreshToken(token));
        assertEquals(List.of(REFRESH_AUDIENCE), claims.getAudience());
        assertEquals("refresh", claims.getClaim("type"));
        assertNotNull(claims.getJWTID());
        assertNotNull(claims.getNotBeforeTime());
    }

    @Test
    void issuedRefreshTokenContainsVerifiableMetadata() throws Exception {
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
    void accessTokenContainsClaimsRequiredByGateway() throws Exception {
        User user = user();
        JWTClaimsSet claims = parse(tokens.createAccessToken(user));

        assertEquals(List.of(ACCESS_AUDIENCE), claims.getAudience());
        assertEquals("access", claims.getClaim("type"));
        assertEquals(user.getId().toString(), claims.getSubject());
        assertEquals("ATHLETE", claims.getClaim("role"));
        assertNotNull(claims.getIssueTime());
        assertNotNull(claims.getNotBeforeTime());
        assertNotNull(claims.getExpirationTime());
        assertFalse(claims.getNotBeforeTime().after(new Date()));
        assertNotNull(claims.getJWTID());
    }

    @Test
    void accessTokenCannotBeUsedAsRefreshToken() {
        assertThrows(AuthenticationException.class,
                () -> tokens.parseRefreshToken(tokens.createAccessToken(user())));
    }

    @Test
    void refreshParserRejectsWrongAudienceAndMissingJti() throws Exception {
        Instant now = Instant.now();
        String wrongAudience = sign(new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .jwtID(UUID.randomUUID().toString())
                .audience(List.of(ACCESS_AUDIENCE))
                .claim("type", "refresh")
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now.minusSeconds(1)))
                .expirationTime(Date.from(now.plusSeconds(60)))
                .build());
        String missingJti = sign(new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .audience(List.of(REFRESH_AUDIENCE))
                .claim("type", "refresh")
                .issueTime(Date.from(now))
                .notBeforeTime(Date.from(now.minusSeconds(1)))
                .expirationTime(Date.from(now.plusSeconds(60)))
                .build());

        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(wrongAudience));
        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(missingJti));
    }

    @Test
    void refreshParserRejectsExpiredToken() throws Exception {
        Instant now = Instant.now();
        String expired = sign(new JWTClaimsSet.Builder()
                .issuer(ISSUER)
                .subject(UUID.randomUUID().toString())
                .jwtID(UUID.randomUUID().toString())
                .audience(List.of(REFRESH_AUDIENCE))
                .claim("type", "refresh")
                .issueTime(Date.from(now.minusSeconds(120)))
                .notBeforeTime(Date.from(now.minusSeconds(120)))
                .expirationTime(Date.from(now.minusSeconds(60)))
                .build());

        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshTokenDetails(expired));
    }

    @Test
    void rejectsEncryptedCompressedJwtWithoutAttemptingDecompression() {
        String jweHeader = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"alg\":\"RSA-OAEP\",\"enc\":\"A256GCM\",\"zip\":\"DEF\"}"
                        .getBytes(StandardCharsets.UTF_8));
        String compactJwe = jweHeader + "..AA.AA.AA";
        assertThrows(AuthenticationException.class, () -> tokens.parseRefreshToken(compactJwe));
    }

    private JWTClaimsSet parse(String token) throws ParseException, JOSEException {
        SignedJWT jwt = SignedJWT.parse(token);
        assertEquals(JWSAlgorithm.HS256, jwt.getHeader().getAlgorithm());
        assertTrue(jwt.verify(new MACVerifier(SECRET.getBytes(StandardCharsets.UTF_8))));
        return jwt.getJWTClaimsSet();
    }

    private static String sign(JWTClaimsSet claims) throws JOSEException {
        SignedJWT signed = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        signed.sign(new MACSigner(SECRET.getBytes(StandardCharsets.UTF_8)));
        return signed.serialize();
    }

    private static User user() {
        return User.builder()
                .id(UUID.randomUUID())
                .username("athlete")
                .role(Role.ATHLETE)
                .build();
    }
}
