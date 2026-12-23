package com.purrprose.security;

import com.purrprose.config.AppProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "dGVzdC1vbmx5LXB1cnItYW5kLXByb3NlLWp3dC1zZWNyZXQtNDgtYnl0ZXMhIQ==";
    private static final UserPrincipal USER = new UserPrincipal(42L, "cat@example.com", "hash", "USER");
    private static final Instant T0 = Instant.parse("2026-01-01T00:00:00Z");

    private JwtService service(String secret, Clock clock) {
        return new JwtService(new AppProperties.Jwt(secret, 60, "purr-and-prose"), clock);
    }

    @Test
    void issuedTokenVerifiesToTheUserId() {
        JwtService jwt = service(SECRET, Clock.fixed(T0, ZoneOffset.UTC));
        var issued = jwt.issue(USER, 0);
        assertThat(jwt.verify(issued.token())).contains(new JwtService.VerifiedToken(42L, 0));
        assertThat(issued.expiresAt()).isEqualTo(T0.plus(Duration.ofMinutes(60)));
    }

    @Test
    void tokenCarriesTheVersionItWasIssuedUnder() {
        JwtService jwt = service(SECRET, Clock.systemUTC());
        assertThat(jwt.verify(jwt.issue(USER, 3).token())).get()
                .extracting(JwtService.VerifiedToken::version).isEqualTo(3);
    }

    @Test
    void expiredTokenIsRejected() {
        String token = service(SECRET, Clock.fixed(T0, ZoneOffset.UTC)).issue(USER, 0).token();
        JwtService later = service(SECRET, Clock.fixed(T0.plus(Duration.ofMinutes(61)), ZoneOffset.UTC));
        assertThat(later.verify(token)).isEmpty();
    }

    @Test
    void tokenSignedWithAnotherKeyIsRejected() {
        String otherSecret = "YW5vdGhlci1rZXktdGhhdC1pcy1hbHNvLWZvcnR5LWVpZ2h0LWJ5dGVzLWxvbmch";
        String forged = service(otherSecret, Clock.systemUTC()).issue(USER, 0).token();
        assertThat(service(SECRET, Clock.systemUTC()).verify(forged)).isEmpty();
    }

    @Test
    void tamperedOrGarbageTokensAreRejected() {
        JwtService jwt = service(SECRET, Clock.systemUTC());
        String token = jwt.issue(USER, 0).token();
        assertThat(jwt.verify(token.substring(0, token.length() - 2) + "xx")).isEmpty();
        assertThat(jwt.verify("not-a-jwt")).isEmpty();
        assertThat(jwt.verify("")).isEmpty();
    }

    @Test
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> service("c2hvcnQ=", Clock.systemUTC()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }
}
