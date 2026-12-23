package com.purrprose.security;

import com.purrprose.common.exception.ApiException;
import com.purrprose.config.AppProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory, fixed-window limiter for the public auth endpoints (brute force and sign-up spam).
 *
 * <p>Keys are strings such as {@code login:<email>|<ip>}. State lives in this JVM only, so it resets on restart
 * and is not shared between instances: fine for a single-node student deployment, not for a cluster
 * (use a shared store such as Redis there).
 */
@Component
public class AuthThrottle {

    /** Above this many tracked keys, expired windows are swept on the next write. */
    private static final int SWEEP_THRESHOLD = 10_000;

    private final Map<String, Attempts> attempts = new ConcurrentHashMap<>();
    private final Duration window;
    private final Clock clock;

    @Autowired
    public AuthThrottle(AppProperties props) {
        this(Duration.ofMinutes(props.throttle().windowMinutes()), Clock.systemUTC());
    }

    AuthThrottle(Duration window, Clock clock) {
        this.window = window;
        this.clock = clock;
    }

    /** Throws 429 if {@code key} has already used up {@code max} attempts in the current window. */
    public void check(String key, int max) {
        Instant now = clock.instant();
        Attempts a = attempts.get(key);
        if (a != null && !a.expired(now, window) && a.count() >= max) {
            long secondsLeft = Duration.between(now, a.start().plus(window)).toSeconds();
            long minutes = Math.max(1, (secondsLeft + 59) / 60);   // round up, never "0 minutes"
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS",
                    "Too many attempts. Please wait about " + minutes + " minute" + (minutes == 1 ? "" : "s")
                            + " and try again.");
        }
    }

    /** Counts one attempt against {@code key}. */
    public void record(String key) {
        Instant now = clock.instant();
        attempts.compute(key, (k, a) -> a == null || a.expired(now, window) ? new Attempts(now, 1) : a.plusOne());
        if (attempts.size() > SWEEP_THRESHOLD) {
            attempts.values().removeIf(a -> a.expired(now, window));
        }
    }

    /** Forgets {@code key}, e.g. after a successful login. */
    public void reset(String key) {
        attempts.remove(key);
    }

    private record Attempts(Instant start, int count) {
        boolean expired(Instant now, Duration window) {
            return !now.isBefore(start.plus(window));
        }

        Attempts plusOne() {
            return new Attempts(start, count + 1);
        }
    }
}
