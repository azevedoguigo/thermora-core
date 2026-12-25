package com.example.thermora_core.user;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.net.URI;
import java.net.http.HttpResponse;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RegistrationTests extends HttpApiTestBase {

    @Test
    void locationHeaderPointsToTheCreatedUser() throws Exception {
        when(userRepository.saveAndFlush(any())).thenAnswer(invocation -> invocation.getArgument(0));

        HttpResponse<String> response = send("POST", "/auth/register",
                "{\"name\":\"New User\",\"email\":\"new@example.com\",\"password\":\"" + password + "\"}", null);

        assertEquals(201, response.statusCode());
        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(saved.capture());
        User user = saved.getValue();
        String location = response.headers().firstValue("Location").orElseThrow();
        assertTrue(location.startsWith("http://localhost:"));
        assertEquals("/users/" + user.getId(), URI.create(location).getPath());

        // Following the header must reach the new account
        when(userRepository.findById(user.getId())).thenReturn(Optional.of(user));
        String token = jwtService.generateTokens(user.getId(), user.getEmail());
        assertEquals(200, send("GET", URI.create(location).getPath(), null, token).statusCode());
    }
}
