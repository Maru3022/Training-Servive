package com.example.training_service.service;

import com.example.training_service.exception.AuthenticationException;
import com.example.training_service.model.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jose.crypto.MACVerifier;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.text.ParseException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {
    private static final JWSAlgorithm SIGNING_ALGORITHM = JWSAlgorithm.HS256;

    private final byte[] signingSecret;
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
        this.signingSecret = secret.getBytes(StandardCharsets.UTF_8);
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
        JWTClaimsSet claims = parseAndValidateSignedToken(token);
        if (!"refresh".equals(claims.getClaim("type"))
                || claims.getAudience() == null
                || !claims.getAudience().contains(refreshAudience)) {
            throw new AuthenticationException("Invalid refresh token");
        }

        String jti = claims.getJWTID();
        if (jti == null || jti.isBlank()) {
            throw new AuthenticationException("Invalid refresh token");
        }

        try {
            UUID userId = UUID.fromString(claims.getSubject());
            return new ParsedRefreshToken(userId, jti, claims.getExpirationTime().toInstant());
        } catch (IllegalArgumentException exception) {
            throw new AuthenticationException("Invalid refresh token");
        }
    }

    public long getAccessExpirationSeconds() {
        return accessExpirationMs / 1000;
    }

    private String createToken(User user, String type, long lifetimeMs, String jti, Instant issuedAt) {
        String audience = "access".equals(type) ? accessAudience : refreshAudience;
        Date issuedAtDate = Date.from(issuedAt);
        Date expirationDate = Date.from(issuedAt.plusMillis(lifetimeMs).truncatedTo(ChronoUnit.SECONDS));
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .jwtID(jti)
                .issuer(issuer)
                .subject(user.getId().toString())
                .audience(List.of(audience))
                .notBeforeTime(Date.from(issuedAt.minusSeconds(1)))
                .claim("username", user.getUsername())
                .claim("role", user.getRole().name())
                .claim("type", type)
                .issueTime(issuedAtDate)
                .expirationTime(expirationDate)
                .build();

        SignedJWT signed = new SignedJWT(new JWSHeader(SIGNING_ALGORITHM), claims);
        try {
            signed.sign(new MACSigner(signingSecret));
            return signed.serialize();
        } catch (JOSEException exception) {
            throw new IllegalStateException("Unable to sign JWT", exception);
        }
    }

    private JWTClaimsSet parseAndValidateSignedToken(String token) {
        try {
            SignedJWT signed = SignedJWT.parse(token);
            if (!SIGNING_ALGORITHM.equals(signed.getHeader().getAlgorithm())) {
                throw new AuthenticationException("Unsupported JWT signing algorithm");
            }
            if (!signed.verify(new MACVerifier(signingSecret))) {
                throw new AuthenticationException("Invalid JWT signature");
            }

            JWTClaimsSet claims = signed.getJWTClaimsSet();
            Date now = new Date();
            Date notBefore = claims.getNotBeforeTime();
            Date expiration = claims.getExpirationTime();
            if (!issuer.equals(claims.getIssuer())
                    || claims.getSubject() == null || claims.getSubject().isBlank()
                    || notBefore == null || notBefore.after(now)
                    || expiration == null || !expiration.after(now)) {
                throw new AuthenticationException("Invalid or expired JWT");
            }
            return claims;
        } catch (ParseException | JOSEException | IllegalArgumentException exception) {
            throw new AuthenticationException("Invalid or expired JWT");
        }
    }

    public record IssuedRefreshToken(String token, String jti, Instant expiresAt) {
    }

    public record ParsedRefreshToken(UUID userId, String jti, Instant expiresAt) {
    }
}
