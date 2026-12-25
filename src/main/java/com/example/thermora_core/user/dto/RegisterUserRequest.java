package com.example.thermora_core.user.dto;

import com.example.thermora_core.shared.validation.MaxUtf8Bytes;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record RegisterUserRequest(
        @NotBlank(message = "Name is required")
        @Size(max = 100, message = "The name must have a maximum of 100 characters")
        String name,

        @NotBlank(message = "Email is required")
        @Email(message = "Invalid e-mail format")
        @Size(max = 150, message = "The e-mail must have a maximum of 150 characters")
        String email,

        @NotBlank(message = "Password is required")
        @Size(min = 6, message = "The password must be at least 6 characters long")
        // BCrypt limit
        @MaxUtf8Bytes(value = 72, message = "The password must not exceed 72 bytes")
        String password
) {}
