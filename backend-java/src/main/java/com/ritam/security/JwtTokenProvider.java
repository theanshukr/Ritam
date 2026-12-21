package com.ritam.security;

import com.ritam.config.RitamProperties;
import com.ritam.user.entity.Role;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class JwtTokenProvider {

    private final RitamProperties properties;
    private SecretKey signingKey;

    @PostConstruct
    public void init() {
        String secret = properties.getSecurity().getJwtSecret();
        if (secret == null || secret.isBlank()) {
            if (properties.getSecurity().isAllowInsecureDevSecret()) {
                secret = "ritam-local-dev-only-secret-key-at-least-32-bytes-long";
            } else {
                throw new IllegalStateException(
                        "Mandatory SECRET_KEY (ritam.security.jwt-secret) is missing. Startup aborted.");
            }
        }
        byte[] keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        if (keyBytes.length < 32) {
            throw new IllegalStateException("JWT secret must be at least 32 bytes for HS256.");
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
    }

    public String generateAccessToken(UUID userId, String email, Role role, UUID organizationId) {
        Instant now = Instant.now();
        Instant expiry = now.plus(properties.getSecurity().getAccessTokenExpirationMinutes(), ChronoUnit.MINUTES);

        JwtBuilder builder = Jwts.builder()
                .subject(userId.toString())
                .claim("email", email)
                .claim("role", role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(signingKey, Jwts.SIG.HS256);

        if (organizationId != null) {
            builder.claim("org_id", organizationId.toString());
        }
        return builder.compact();
    }

    public Claims parseAndValidate(String token) {
        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public UUID getUserId(String token) {
        return UUID.fromString(parseAndValidate(token).getSubject());
    }
}
