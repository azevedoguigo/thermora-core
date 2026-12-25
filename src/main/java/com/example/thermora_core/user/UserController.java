package com.example.thermora_core.user;

import com.example.thermora_core.user.dto.UpdateUserRequest;
import com.example.thermora_core.user.dto.UserResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/users")
public class UserController {
    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping("/{id}")
    public ResponseEntity<UserResponse> findById(
            @PathVariable UUID id,
            @AuthenticationPrincipal UUID currentUserId
    ) {
        requireOwnership(id, currentUserId);
        UserResponse response = userService.findById(id);

        return ResponseEntity.ok(response);
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> getCurrentUser(@AuthenticationPrincipal UUID currentUserId) {
        return ResponseEntity.ok(userService.findById(currentUserId));
    }

    @PatchMapping("/{id}")
    public ResponseEntity<UserResponse> updateName(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateUserRequest request,
            @AuthenticationPrincipal UUID currentUserId
    ) {
        requireOwnership(id, currentUserId);
        return ResponseEntity.ok(userService.updateName(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID id,
            @AuthenticationPrincipal UUID currentUserId
    ) {
        requireOwnership(id, currentUserId);
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }

    private static void requireOwnership(UUID id, UUID currentUserId) {
        if (!id.equals(currentUserId)) {
            throw new AccessDeniedException("Users can only access their own account");
        }
    }
}
