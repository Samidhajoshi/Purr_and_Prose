package com.purrprose.security;

import com.purrprose.common.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AuthThrottleTest {

    private static final Duration WINDOW = Duration.ofMinutes(15);
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-01-01T00:00:00Z"));
    private final AuthThrottle throttle = new AuthThrottle(WINDOW, new Clock() {
        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return this; }
        @Override public Instant instant() { return now.get(); }
    });

    private void recordTimes(String key, int n) {
        for (int i = 0; i < n; i++) {
            throttle.record(key);
        }
    }

    @Test
    void allowsUpToTheLimitThenRejectsWith429() {
        recordTimes("k", 4);
        assertThatCode(() -> throttle.check("k", 5)).doesNotThrowAnyException();
        throttle.record("k");
        assertThatThrownBy(() -> throttle.check("k", 5))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus().value()).isEqualTo(429);
                    assertThat(e.getCode()).isEqualTo("TOO_MANY_ATTEMPTS");
                    assertThat(e.getMessage()).contains("15 minutes");
                });
    }

    @Test
    void windowExpiryAndResetBothClearTheCount() {
        recordTimes("a", 5);
        recordTimes("b", 5);
        now.set(now.get().plus(WINDOW));
        assertThatCode(() -> throttle.check("a", 5)).doesNotThrowAnyException();

        now.set(now.get().plus(WINDOW));
        recordTimes("b", 5);
        throttle.reset("b");
        assertThatCode(() -> throttle.check("b", 5)).doesNotThrowAnyException();
    }

    @Test
    void keysAreIndependent() {
        recordTimes("cat@example.com|1.2.3.4", 5);
        assertThatCode(() -> throttle.check("dog@example.com|1.2.3.4", 5)).doesNotThrowAnyException();
    }

    @Test
    void retryHintCountsDownAndNeverSaysZero() {
        recordTimes("k", 1);
        now.set(now.get().plus(Duration.ofMinutes(14)).plusSeconds(30));
        assertThatThrownBy(() -> throttle.check("k", 1)).hasMessageContaining("about 1 minute ");
    }
}
