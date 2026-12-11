package com.example.approvalflow.service;

import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public List<UserResponseDto> findAll() {
        return userRepository.findAll().stream().map(this::toDto).toList();
    }

    public UserResponseDto findById(String id) {
        return toDto(getRequiredUser(id));
    }

    public UserResponseDto setActive(String id, boolean active) {
        User user = getRequiredUser(id);
        user.setActive(active);
        user.setUpdatedAt(Instant.now());
        user.setVersion(user.getVersion() + 1);
        return toDto(userRepository.save(user));
    }

    public User getRequiredUser(String id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    public void requireActive(User user, String operation) {
        if (!user.isActive()) {
            throw new BadRequestException(operation + " is not allowed for inactive users");
        }
    }

    private UserResponseDto toDto(User user) {
        return new UserResponseDto(
                user.getId(), user.getName(), user.getEmail(), user.getRole(),
                user.isActive(), user.getActiveRequestCount()
        );
    }
}
