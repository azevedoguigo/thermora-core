package com.example.thermora_core.user;

import org.junit.jupiter.api.Test;

import java.net.http.HttpResponse;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class UserAccessTests extends HttpApiTestBase {

    private static final Pattern ACCESS_TOKEN = Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    @Test
    void tokenFromLoginGivesAccessToCurrentUser() throws Exception {
        HttpResponse<String> login = send("POST", "/auth/login",
                "{\"email\":\"" + owner.getEmail() + "\",\"password\":\"" + password + "\"}", null);
        assertEquals(200, login.statusCode());
        Matcher matcher = ACCESS_TOKEN.matcher(login.body());
        assertTrue(matcher.find());

        HttpResponse<String> me = send("GET", "/users/me", null, matcher.group(1));

        assertEquals(200, me.statusCode());
        assertTrue(me.body().contains(owner.getId().toString()));
    }

    @Test
    void requestWithoutTokenIsRejected() throws Exception {
        assertEquals(401, send("GET", "/users/me", null, null).statusCode());
        assertEquals(401, send("DELETE", "/users/" + owner.getId(), null, null).statusCode());

        verify(userRepository, never()).deleteById(any());
    }

    @Test
    void ownerCanReadUpdateAndDeleteOwnAccount() throws Exception {
        String path = "/users/" + owner.getId();

        assertEquals(200, send("GET", path, null, ownerToken).statusCode());
        assertEquals(200, send("PATCH", path, "{\"name\":\"New Name\"}", ownerToken).statusCode());
        assertEquals("New Name", owner.getName());
        assertEquals(204, send("DELETE", path, null, ownerToken).statusCode());
        verify(userRepository).deleteById(owner.getId());
    }

    @Test
    void userCannotReadAnotherAccount() throws Exception {
        HttpResponse<String> response = send("GET", "/users/" + other.getId(), null, ownerToken);

        assertEquals(403, response.statusCode());
    }

    @Test
    void userCannotUpdateAnotherAccount() throws Exception {
        HttpResponse<String> response =
                send("PATCH", "/users/" + other.getId(), "{\"name\":\"Hijacked\"}", ownerToken);

        assertEquals(403, response.statusCode());
        assertEquals("Test User", other.getName());
    }

    @Test
    void userCannotDeleteAnotherAccount() throws Exception {
        HttpResponse<String> response = send("DELETE", "/users/" + other.getId(), null, ownerToken);

        assertEquals(403, response.statusCode());
        verify(userRepository, never()).deleteById(any());
    }
}
