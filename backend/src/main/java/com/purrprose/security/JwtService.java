package com.purrprose.security;

import com.purrprose.config.AppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Optional;

/**
 * Issues and verifies HMAC-SHA JWTs (jjwt picks HS256/384/512 from the key length). The subject is the numeric user id (stable even if the email changes).
 */
@Service
public class JwtService {

    private static final int MIN_KEY_BYTES = 32; // HMAC-SHA JWTs require >= 256-bit keys

    private final SecretKey key;
    private final long expirationMinutes;
    private final String issuer;
    private final Clock clock;

    @Autowired
    public JwtService(AppProperties props) {
        this(props.jwt(), Clock.systemUTC());
    }

    JwtService(AppProperties.Jwt jwt, Clock clock) {
        byte[] bytes = Decoders.BASE64.decode(jwt.secret());
        if (bytes.length < MIN_KEY_BYTES) {
            throw new IllegalStateException("JWT_SECRET must decode to at least 32 bytes (generate with: openssl rand -base64 48)");
        }
        this.key = Keys.hmacShaKeyFor(bytes);
        this.expirationMinutes = jwt.expirationMinutes();
        this.issuer = jwt.issuer();
        this.clock = clock;
    }

    public IssuedToken issue(UserPrincipal user) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(expirationMinutes, ChronoUnit.MINUTES);
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(String.valueOf(user.id()))
                .claim("role", user.role())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .signWith(key)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    /** @return the user id if the token is authentic, unexpired and from this issuer; empty otherwise. */
    public Optional<Long> verify(String token) {
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .clock(() -> Date.from(clock.instant()))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
            return Optional.of(Long.parseLong(claims.getSubject()));
        } catch (JwtException | IllegalArgumentException e) {
            return Optional.empty();
        }
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }
}
