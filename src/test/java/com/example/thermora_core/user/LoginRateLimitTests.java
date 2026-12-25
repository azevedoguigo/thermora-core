package com.example.thermora_core.user;

import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Each test uses its own email because the counters live as long as the shared application context. */
class LoginRateLimitTests extends HttpApiTestBase {

    private static final int DEFAULT_ACCOUNT_LIMIT = 5;

    @Test
    void blocksEvenTheCorrectPasswordAfterTooManyFailures() throws Exception {
        String email = "limited@example.com";
        givenUser(email);

        failUntilLimit(email);

        assertTooManyRequests(login(email, password));
        assertTooManyRequests(login(email.toUpperCase(), password));
        assertEquals(200, login(owner.getEmail(), password).statusCode());
    }

    @Test
    void unknownEmailIsLimitedLikeAnExistingOne() throws Exception {
        String email = "limited-unknown@example.com";

        failUntilLimit(email);

        assertTooManyRequests(login(email, "wrong"));
    }

    @Test
    void successfulLoginResetsTheCounter() throws Exception {
        String email = "reset@example.com";
        givenUser(email);

        for (int i = 0; i < DEFAULT_ACCOUNT_LIMIT - 1; i++) {
            assertEquals(401, login(email, "wrong").statusCode());
        }
        assertEquals(200, login(email, password).statusCode());

        assertEquals(401, login(email, "wrong").statusCode());
        assertEquals(200, login(email, password).statusCode());
    }

    private void failUntilLimit(String email) throws Exception {
        for (int i = 0; i < DEFAULT_ACCOUNT_LIMIT; i++) {
            assertEquals(401, login(email, "wrong").statusCode());
        }
    }

    private HttpResponse<String> login(String email, String password) throws Exception {
        return send("POST", "/auth/login",
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", null);
    }

    private static void assertTooManyRequests(HttpResponse<String> response) {
        assertEquals(429, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("")
                .startsWith("application/problem+json"));
        long retryAfter = response.headers().firstValueAsLong("Retry-After").orElse(0);
        assertTrue(retryAfter > 0 && retryAfter <= 900);
    }
}
