package com.example.thermora_core.shared.exception;

import java.time.Duration;

public class TooManyLoginAttemptsException extends RuntimeException {
    private final Duration retryAfter;

    public TooManyLoginAttemptsException(Duration retryAfter) {
        super("Too many login attempts. Try again later");
        this.retryAfter = retryAfter;
    }

    public Duration getRetryAfter() {
        return retryAfter;
    }
}
