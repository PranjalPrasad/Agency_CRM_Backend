package com.DM.CRM.security;
import com.DM.CRM.config.SecurityProperties;
import com.DM.CRM.enums.Role;
import com.DM.CRM.exception.UnauthorizedException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

/**
 * Creates and reads JWTs. Two kinds:
 * ACCESS = short token for API calls (userId, role, clientId).
 * MFA    = very short token given after the password step, only accepted by /auth/mfa/verify.
 */
@Service
public class JwtService {

    private static final String TYPE_ACCESS = "ACCESS";
    private static final String TYPE_MFA = "MFA";
    private static final String CLAIM_ROLE = "role";
    private static final String CLAIM_CLIENT_ID = "clientId";
    private static final String CLAIM_AGENCY_ID = "agencyId";
    private static final String CLAIM_TYPE = "tokenType";

    private final SecurityProperties properties;
    private final SecretKey key;

    public JwtService(SecurityProperties properties) {
        this.properties = properties;
        String secret = properties.jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("app.security.jwt-secret must be set (JWT_SECRET) and be at least 32 characters");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(Long userId, Role role, Long clientId, Long agencyId) {
        Instant now = Instant.now();
        var builder = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(String.valueOf(userId))
                .claim(CLAIM_TYPE, TYPE_ACCESS)
                .claim(CLAIM_ROLE, role.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofMinutes(properties.accessTokenMinutes()))));
        if (clientId != null) {
            builder.claim(CLAIM_CLIENT_ID, clientId);
        }
        if (agencyId != null) {
            builder.claim(CLAIM_AGENCY_ID, agencyId);
        }
        return builder.signWith(key).compact();
    }

    public String generateMfaToken(Long userId, Long agencyId) {
        Instant now = Instant.now();
        return Jwts.builder()
                .id(UUID.randomUUID().toString())
                .issuer(properties.issuer())
                .subject(String.valueOf(userId))
                .claim(CLAIM_TYPE, TYPE_MFA)
                .claim(CLAIM_AGENCY_ID, agencyId)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(Duration.ofMinutes(properties.mfaTokenMinutes()))))
                .signWith(key)
                .compact();
    }

    public JwtPayload parseAccessToken(String token) {
        return parse(token, TYPE_ACCESS);
    }

    public JwtPayload parseMfaToken(String token) {
        return parse(token, TYPE_MFA);
    }

    public long getAccessTokenSeconds() {
        return Duration.ofMinutes(properties.accessTokenMinutes()).toSeconds();
    }

    private JwtPayload parse(String token, String expectedType) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(properties.issuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            String type = claims.get(CLAIM_TYPE, String.class);
            if (!expectedType.equals(type)) {
                throw new UnauthorizedException("Invalid token type");
            }
            Long userId = Long.valueOf(claims.getSubject());

            Role role = null;
            String roleName = claims.get(CLAIM_ROLE, String.class);
            if (roleName != null) {
                role = Role.valueOf(roleName);
            }
            Long clientId = null;
            Object clientClaim = claims.get(CLAIM_CLIENT_ID);
            if (clientClaim instanceof Number number) {
                clientId = number.longValue();
            }
            Long agencyId = null;
            Object agencyClaim = claims.get(CLAIM_AGENCY_ID);
            if (agencyClaim instanceof Number number) {
                agencyId = number.longValue();
            }
            return new JwtPayload(userId, role, clientId, type, agencyId);
        } catch (JwtException | IllegalArgumentException e) {
            throw new UnauthorizedException("Invalid or expired token");
        }
    }
}
