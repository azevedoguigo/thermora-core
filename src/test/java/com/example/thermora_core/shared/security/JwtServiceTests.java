package com.example.thermora_core.shared.security;

import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTests {

    private static final String EMAIL = "user@example.com";
    private static final long ONE_MINUTE_MS = 60_000;

    private final String secret = randomSecret();
    private final JwtService jwtService = new JwtService(secret, ONE_MINUTE_MS);

    @Test
    void acceptsTokenItGenerated() {
        UUID userId = UUID.randomUUID();

        String token = jwtService.generateTokens(userId, EMAIL);

        assertTrue(jwtService.isTokenValid(token));
        assertEquals(userId, jwtService.extractUserId(token));
    }

    @Test
    void rejectsExpiredToken() {
        String token = new JwtService(secret, -ONE_MINUTE_MS).generateTokens(UUID.randomUUID(), EMAIL);

        assertFalse(jwtService.isTokenValid(token));
    }

    @Test
    void rejectsTokenSignedWithAnotherKey() {
        String token = new JwtService(randomSecret(), ONE_MINUTE_MS).generateTokens(UUID.randomUUID(), EMAIL);

        assertFalse(jwtService.isTokenValid(token));
    }

    @Test
    void rejectsMalformedToken() {
        assertFalse(jwtService.isTokenValid("not-a-jwt"));
    }

    private static String randomSecret() {
        return UUID.randomUUID().toString() + UUID.randomUUID();
    }
}
