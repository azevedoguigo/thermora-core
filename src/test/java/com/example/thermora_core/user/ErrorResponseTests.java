package com.example.thermora_core.user;

import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ErrorResponseTests extends HttpApiTestBase {

    @Test
    void missingOrInvalidTokenReturns401() throws Exception {
        assertUnauthorized(send("GET", "/users/me", null, null));
        assertUnauthorized(send("GET", "/users/me", null, "not-a-jwt"));
    }

    @Test
    void wrongPasswordAndUnknownEmailReturnTheSame401() throws Exception {
        HttpResponse<String> wrongPassword =
                send("POST", "/auth/login", loginBody(owner.getEmail(), "wrong"), null);
        HttpResponse<String> unknownEmail =
                send("POST", "/auth/login", loginBody("unknown@example.com", "wrong"), null);

        assertUnauthorized(wrongPassword);
        assertUnauthorized(unknownEmail);
        assertTrue(wrongPassword.body().contains("Invalid email or password"));
        assertTrue(unknownEmail.body().contains("Invalid email or password"));
    }

    @Test
    void anotherUsersAccountReturns403WithBody() throws Exception {
        assertProblem(403, send("GET", "/users/" + other.getId(), null, ownerToken));
    }

    @Test
    void duplicateEmailReturns409() throws Exception {
        when(userRepository.existsByEmail(owner.getEmail())).thenReturn(true);

        assertProblem(409, send("POST", "/auth/register", registerBody(owner.getEmail(), password), null));
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void deletedAccountReturns404OnEveryOperation() throws Exception {
        UUID deletedId = UUID.randomUUID();
        String token = jwtService.generateTokens(deletedId, "deleted@example.com");
        String path = "/users/" + deletedId;

        assertProblem(404, send("GET", path, null, token));
        assertProblem(404, send("PATCH", path, "{\"name\":\"New Name\"}", token));
        assertProblem(404, send("DELETE", path, null, token));
    }

    @Test
    void passwordOverBcryptLimitReturns400() throws Exception {
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        assertInvalidPassword("a".repeat(73));
        // 37 characters, but 74 bytes in UTF-8
        assertInvalidPassword("\u00e9".repeat(37));
        assertEquals(201, send("POST", "/auth/register",
                registerBody("new@example.com", "a".repeat(72)), null).statusCode());
    }

    @Test
    void emailOverColumnLimitReturns400() throws Exception {
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        HttpResponse<String> tooLong =
                send("POST", "/auth/register", registerBody(emailWithLength(151), password), null);
        HttpResponse<String> atLimit =
                send("POST", "/auth/register", registerBody(emailWithLength(150), password), null);

        assertProblem(400, tooLong);
        assertTrue(tooLong.body().contains("maximum of 150 characters"));
        assertEquals(201, atLimit.statusCode());
    }

    @Test
    void unicodeBlankNameIsRejectedByValidation() throws Exception {
        // Em space: must be caught before the entity, whose IllegalArgumentException becomes a 500
        String body = "{\"name\":\"\\u2003\"}";

        HttpResponse<String> response = send("PATCH", "/users/" + owner.getId(), body, ownerToken);

        assertProblem(400, response);
        assertTrue(response.body().contains("Name is required"));
    }

    @Test
    void unexpectedIllegalArgumentReturns500WithoutLeakingDetails() throws Exception {
        when(userRepository.findByEmail(any())).thenThrow(new IllegalArgumentException("internal detail"));

        HttpResponse<String> response = send("POST", "/auth/login", loginBody(owner.getEmail(), password), null);

        assertEquals(500, response.statusCode());
        assertFalse(response.body().contains("internal detail"));
    }

    @Test
    void malformedJsonReturns400() throws Exception {
        assertEquals(400, send("POST", "/auth/login", "{", null).statusCode());
    }

    @Test
    void unexpectedErrorReturns500WithoutLeakingDetails() throws Exception {
        when(userRepository.findByEmail(any())).thenThrow(new IllegalStateException("internal detail"));

        HttpResponse<String> response = send("POST", "/auth/login", loginBody(owner.getEmail(), password), null);

        assertEquals(500, response.statusCode());
        assertFalse(response.body().contains("internal detail"));
    }

    private void assertInvalidPassword(String invalidPassword) throws Exception {
        HttpResponse<String> response =
                send("POST", "/auth/register", registerBody("new@example.com", invalidPassword), null);

        assertProblem(400, response);
        assertTrue(response.body().contains("must not exceed 72 bytes"));
    }

    private static void assertUnauthorized(HttpResponse<String> response) {
        assertProblem(401, response);
        assertEquals("Bearer", response.headers().firstValue("WWW-Authenticate").orElse(null));
    }

    private static void assertProblem(int status, HttpResponse<String> response) {
        assertEquals(status, response.statusCode());
        assertTrue(response.headers().firstValue("Content-Type").orElse("")
                .startsWith("application/problem+json"));
    }

    /** Valid address: every domain label stays within the 63-character limit. */
    private static String emailWithLength(int length) {
        String suffix = "." + "b".repeat(60) + "." + "c".repeat(20) + ".com";
        String prefix = "user@";
        return prefix + "a".repeat(length - prefix.length() - suffix.length()) + suffix;
    }

    private static String loginBody(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }

    private static String registerBody(String email, String password) {
        return "{\"name\":\"Test User\",\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
    }
}
