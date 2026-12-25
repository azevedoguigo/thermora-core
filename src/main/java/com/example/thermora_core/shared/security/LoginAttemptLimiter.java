package com.example.thermora_core.shared.security;

import com.example.thermora_core.shared.exception.TooManyLoginAttemptsException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Limits login attempts per email and IP address, and per IP address.
 * IPv6 addresses are grouped by /64 network, since a single client usually controls a whole one.
 * Counters are kept in memory, so each application instance counts separately.
 */
@Component
public class LoginAttemptLimiter {

    private static final int IPV6_NETWORK_BYTES = 8;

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

        String network = toNetwork(ipAddress);

        // The IP limit comes first: it also bounds how many entries one network can create
        count(Key.forNetwork(network), properties.maxAttemptsPerIp(), now);
        count(new Key(network, email), properties.maxAttemptsPerAccount(), now);
    }

    /** Clears the account counter and stops counting the successful attempt against the IP address. */
    public void registerSuccess(String email, String ipAddress) {
        String network = toNetwork(ipAddress);
        attemptsByKey.remove(new Key(network, email));
        attemptsByKey.computeIfPresent(Key.forNetwork(network), (key, attempts) ->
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

    private static String toNetwork(String ipAddress) {
        if (!ipAddress.contains(":")) {
            return ipAddress;
        }
        try {
            String withoutZone = ipAddress.split("%", 2)[0].replaceAll("[\\[\\]]", "");
            // Brackets force parsing as an IPv6 literal, so this never triggers a DNS lookup
            InetAddress address = InetAddress.getByName("[" + withoutZone + "]");
            if (address instanceof Inet6Address) {
                return HexFormat.of().formatHex(address.getAddress(), 0, IPV6_NETWORK_BYTES) + "/64";
            }
            // IPv4-mapped addresses (::ffff:a.b.c.d) are returned as IPv4
            return address.getHostAddress();
        } catch (UnknownHostException ex) {
            return ipAddress;
        }
    }

    private record Key(String network, String email) {
        static Key forNetwork(String network) {
            return new Key(network, null);
        }
    }

    private record Attempts(int count, Instant expiresAt) {
        boolean isExpired(Instant now) {
            return !now.isBefore(expiresAt);
        }
    }
}
