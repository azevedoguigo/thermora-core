package com.example.thermora_core.shared.security;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * @param maxAttemptsPerAccount failed logins allowed per email and IP address in each window
 * @param maxAttemptsPerIp      failed logins allowed per IP address, across all emails, in each window
 * @param window                how long failed attempts are counted, starting at the first one
 */
@Validated
@ConfigurationProperties("security.login-rate-limit")
public record LoginRateLimitProperties(
        @DefaultValue("5") @Min(1) int maxAttemptsPerAccount,
        @DefaultValue("50") @Min(1) int maxAttemptsPerIp,
        @DefaultValue("15m") @NotNull Duration window
) {}
