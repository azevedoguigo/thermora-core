package com.example.thermora_core.user;

import com.example.thermora_core.shared.exception.EmailAlreadyExistsException;
import com.example.thermora_core.shared.security.JwtService;
import com.example.thermora_core.shared.security.LoginAttemptLimiter;
import com.example.thermora_core.user.dto.AuthResponse;
import com.example.thermora_core.user.dto.LoginRequest;
import com.example.thermora_core.user.dto.RegisterUserRequest;
import com.example.thermora_core.user.dto.UserResponse;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
    private static final String UNIQUE_EMAIL_CONSTRAINT = "uk_users_email";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final LoginAttemptLimiter loginAttemptLimiter;

    public AuthService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            LoginAttemptLimiter loginAttemptLimiter
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.loginAttemptLimiter = loginAttemptLimiter;
    }

    @Transactional
    public UserResponse register(RegisterUserRequest request) {
        String normalizedEmail = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyExistsException("Email already registered");
        }

        String hashedPassword = passwordEncoder.encode(request.password());
        User newUser = new User(request.name(), normalizedEmail, hashedPassword);

        try {
            // Flushes here so a concurrent registration is detected before the commit
            User savedUser = userRepository.saveAndFlush(newUser);
            return UserResponse.fromEntity(savedUser);
        } catch (DataIntegrityViolationException ex) {
            if (isDuplicateEmail(ex)) {
                throw new EmailAlreadyExistsException("Email already registered");
            }
            throw ex;
        }
    }

    private static boolean isDuplicateEmail(DataIntegrityViolationException ex) {
        return ex.getCause() instanceof ConstraintViolationException violation
                && UNIQUE_EMAIL_CONSTRAINT.equalsIgnoreCase(violation.getConstraintName());
    }

    public AuthResponse login(LoginRequest request, String ipAddress) {
        String normalizedEmail = request.email().trim().toLowerCase();
        loginAttemptLimiter.registerAttempt(normalizedEmail, ipAddress);

        User user = userRepository
                .findByEmail(normalizedEmail)
                .orElseThrow(() -> new BadCredentialsException("Invalid email or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid email or password");
        }

        loginAttemptLimiter.registerSuccess(normalizedEmail, ipAddress);

        String token = jwtService.generateTokens(user.getId(), user.getEmail());
        return new AuthResponse(token);
    }
}
