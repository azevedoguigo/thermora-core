package com.example.thermora_core.shared.security;

import com.example.thermora_core.shared.exception.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Limits login attempts per email and IP address, and per IP address.
 * Counters are kept in memory, so each application instance counts separately.
 */
@Component
public class LoginAttemptLimiter {

    private final LoginRateLimitProperties properties;
    private final Clock clock;
    private final ConcurrentMap<Key, Attempts> attemptsByKey = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextCleanup;

    @Autowired
    public LoginAttemptLimiter(LoginRateLimitProperties properties) {
        this(properties, Clock.systemUTC());
    }

    LoginAttemptLimiter(LoginRateLimitProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
        this.nextCleanup = new AtomicReference<>(clock.instant().plus(properties.window()));
    }

    /**
     * Counts the attempt before the password is checked, so parallel requests can't exceed the limit.
     *
     * @throws TooManyLoginAttemptsException if a limit has been reached
     */
    public void registerAttempt(String email, String ipAddress) {
        Instant now = clock.instant();
        removeExpired(now);

        // The IP limit comes first: it also bounds how many entries one address can create
        count(Key.forIp(ipAddress), properties.maxAttemptsPerIp(), now);
        count(new Key(ipAddress, email), properties.maxAttemptsPerAccount(), now);
    }

    /** Clears the account counter and stops counting the successful attempt against the IP address. */
    public void registerSuccess(String email, String ipAddress) {
        attemptsByKey.remove(new Key(ipAddress, email));
        attemptsByKey.computeIfPresent(Key.forIp(ipAddress), (key, attempts) ->
                attempts.count() <= 1 ? null : new Attempts(attempts.count() - 1, attempts.expiresAt()));
    }

    int trackedKeys() {
        return attemptsByKey.size();
    }

    private void count(Key key, int limit, Instant now) {
        Attempts updated = attemptsByKey.compute(key, (ignored, current) -> {
            if (current == null || current.isExpired(now)) {
                return new Attempts(1, now.plus(properties.window()));
            }
            // Stops at limit + 1, which marks the key as blocked
            return new Attempts(Math.min(current.count(), limit) + 1, current.expiresAt());
        });

        if (updated.count() > limit) {
            throw new TooManyLoginAttemptsException(Duration.between(now, updated.expiresAt()));
        }
    }

    private void removeExpired(Instant now) {
        Instant scheduled = nextCleanup.get();
        if (!now.isBefore(scheduled) && nextCleanup.compareAndSet(scheduled, now.plus(properties.window()))) {
            attemptsByKey.values().removeIf(attempts -> attempts.isExpired(now));
        }
    }

    private record Key(String ipAddress, String email) {
        static Key forIp(String ipAddress) {
            return new Key(ipAddress, null);
        }
    }

    private record Attempts(int count, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
