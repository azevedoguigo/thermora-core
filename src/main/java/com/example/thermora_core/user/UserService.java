package com.example.thermora_core.user;

import com.example.thermora_core.shared.exception.ResourceNotFoundException;
import com.example.thermora_core.user.dto.UpdateUserRequest;
import com.example.thermora_core.user.dto.UserResponse;
import jakarta.persistence.EntityNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public UserResponse findById(UUID id) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("User not found"));

        return UserResponse.fromEntity(user);
    }

    @Transactional
    public UserResponse updateName(UUID id, UpdateUserRequest request) {
        User user = userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Usuário não encontrado com ID: " + id));

        user.updateName(request.name());
        return UserResponse.fromEntity(user);
    }
}
