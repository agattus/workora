package com.workora.security;

import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.RoleCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final WorkoraProperties properties;
    private final Clock clock;
    private final SecretKey key;

    public JwtService(WorkoraProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        String secret = properties.getJwt().getSecret();
        if (secret == null || secret.length() < 32) {
            throw new IllegalStateException("WORKORA_JWT_SECRET must be at least 32 characters");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String createAccessToken(UUID userId, UUID membershipId, UUID tenantId, RoleCode role, int tokenVersion) {
        Instant now = clock.instant();
        Instant exp = now.plusSeconds(properties.getJwt().getAccessTokenMinutes() * 60L);
        return Jwts.builder()
                .issuer(properties.getJwt().getIssuer())
                .subject(userId.toString())
                .claim("mid", membershipId.toString())
                .claim("tid", tenantId.toString())
                .claim("role", role.name())
                .claim("tv", tokenVersion)
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp))
                .signWith(key)
                .compact();
    }

    public AccessClaims parse(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.getJwt().getIssuer())
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            Integer tokenVersion = claims.get("tv", Integer.class);
            return new AccessClaims(
                    UUID.fromString(claims.getSubject()),
                    UUID.fromString(claims.get("mid", String.class)),
                    UUID.fromString(claims.get("tid", String.class)),
                    RoleCode.valueOf(claims.get("role", String.class)),
                    tokenVersion == null ? 0 : tokenVersion
            );
        } catch (Exception ex) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    public record AccessClaims(UUID userId, UUID membershipId, UUID tenantId, RoleCode role, int tokenVersion) {
    }
}
