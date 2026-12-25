package com.example.thermora_core.shared.security;

import com.example.thermora_core.shared.exception.TooManyLoginAttemptsException;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LoginAttemptLimiterTests {

    private static final String EMAIL = "user@example.com";
    private static final String IP = "192.0.2.1";
    private static final String OTHER_IP = "192.0.2.2";
    private static final int ACCOUNT_LIMIT = 3;
    private static final int IP_LIMIT = 6;
    private static final Duration WINDOW = Duration.ofMinutes(15);

    private final MutableClock clock = new MutableClock();
    private final LoginAttemptLimiter limiter = new LoginAttemptLimiter(
            new LoginRateLimitProperties(ACCOUNT_LIMIT, IP_LIMIT, WINDOW), clock);

    @Test
    void blocksAccountUntilWindowEnds() {
        attempt(ACCOUNT_LIMIT, EMAIL, IP);
        clock.advance(Duration.ofMinutes(5));

        assertEquals(Duration.ofMinutes(10), assertBlocked(EMAIL, IP).getRetryAfter());

        // Blocked attempts must not extend the window
        clock.advance(Duration.ofMinutes(10));
        assertDoesNotThrow(() -> limiter.registerAttempt(EMAIL, IP));
    }

    @Test
    void blockedAccountStaysAvailableFromAnotherIp() {
        attempt(ACCOUNT_LIMIT, EMAIL, IP);

        assertBlocked(EMAIL, IP);
        assertDoesNotThrow(() -> limiter.registerAttempt(EMAIL, OTHER_IP));
    }

    @Test
    void blocksIpThatTriesManyAccounts() {
        IntStream.range(0, IP_LIMIT).forEach(i -> limiter.registerAttempt("user" + i + "@example.com", IP));

        assertBlocked("another@example.com", IP);
        assertDoesNotThrow(() -> limiter.registerAttempt("another@example.com", OTHER_IP));
    }

    @Test
    void ipv6AddressesInTheSameNetworkShareTheLimit() {
        IntStream.rangeClosed(1, ACCOUNT_LIMIT).forEach(i -> limiter.registerAttempt(EMAIL, "2001:db8:0:1::" + i));

        assertBlocked(EMAIL, "2001:db8:0:1:ffff:ffff:ffff:ffff");
        assertBlocked(EMAIL, "2001:0DB8:0000:0001:0:0:0:99%eth0");
        assertDoesNotThrow(() -> limiter.registerAttempt(EMAIL, "2001:db8:0:2::1"));
    }

    @Test
    void ipv4MappedAddressSharesTheIpv4Limit() {
        attempt(ACCOUNT_LIMIT, EMAIL, IP);

        assertBlocked(EMAIL, "::ffff:" + IP);
        assertDoesNotThrow(() -> limiter.registerAttempt(EMAIL, "::ffff:" + OTHER_IP));
    }

    @Test
    void successClearsCounterForTheWholeIpv6Network() {
        attempt(ACCOUNT_LIMIT, EMAIL, "2001:db8:0:1::1");
        limiter.registerSuccess(EMAIL, "2001:db8:0:1::2");

        assertDoesNotThrow(() -> limiter.registerAttempt(EMAIL, "2001:db8:0:1::3"));
    }

    @Test
    void unparseableAddressIsStillLimited() {
        attempt(ACCOUNT_LIMIT, EMAIL, "not:an:address");

        assertBlocked(EMAIL, "not:an:address");
    }

    @Test
    void successClearsAccountCounter() {
        attempt(ACCOUNT_LIMIT, EMAIL, IP);
        limiter.registerSuccess(EMAIL, IP);

        assertDoesNotThrow(() -> attempt(ACCOUNT_LIMIT, EMAIL, IP));
    }

    @Test
    void successfulLoginsDoNotCountAgainstIp() {
        for (int i = 0; i < IP_LIMIT * 2; i++) {
            limiter.registerAttempt(EMAIL, IP);
            limiter.registerSuccess(EMAIL, IP);
        }

        assertEquals(0, limiter.trackedKeys());
    }

    @Test
    void successDoesNotEraseOtherFailuresFromIp() {
        IntStream.range(0, IP_LIMIT - 1).forEach(i -> limiter.registerAttempt("user" + i + "@example.com", IP));
        limiter.registerAttempt(EMAIL, IP);
        limiter.registerSuccess(EMAIL, IP);
        limiter.registerAttempt("last@example.com", IP);

        assertBlocked("another@example.com", IP);
    }

    @Test
    void parallelAttemptsCannotExceedLimit() {
        long allowed = IntStream.range(0, 200).parallel().filter(i -> {
            try {
                limiter.registerAttempt(EMAIL, IP);
                return true;
            } catch (TooManyLoginAttemptsException ex) {
                return false;
            }
        }).count();

        assertEquals(ACCOUNT_LIMIT, allowed);
    }

    @Test
    void removesExpiredCounters() {
        attempt(1, EMAIL, IP);
        clock.advance(WINDOW);
        attempt(1, EMAIL, OTHER_IP);

        assertEquals(2, limiter.trackedKeys());
    }

    private void attempt(int times, String email, String ip) {
        for (int i = 0; i < times; i++) {
            limiter.registerAttempt(email, ip);
        }
    }

    private TooManyLoginAttemptsException assertBlocked(String email, String ip) {
        return assertThrows(TooManyLoginAttemptsException.class, () -> limiter.registerAttempt(email, ip));
    }

    private static class MutableClock extends Clock {
        private Instant now = Instant.parse("2026-01-01T00:00:00Z");

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public Instant instant() {
            return now;
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }
    }
}
