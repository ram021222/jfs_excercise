package com.training.userregistration.service;

import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.common.exception.DuplicateEmailException;
import com.training.userregistration.common.exception.ResourceNotFoundException;
import com.training.userregistration.model.User;
import com.training.userregistration.repository.UserRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository users;
    private final MongoCounterService counterService;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserRepository users, MongoCounterService counterService,
                       PasswordEncoder passwordEncoder) {
        this.users = users;
        this.counterService = counterService;
        this.passwordEncoder = passwordEncoder;
    }

    public UserResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.getEmail());

        if (users.findByEmailIgnoreCase(email).isPresent()) {
            throw new DuplicateEmailException("An account with this email already exists");
        }

        User user = new User(
                counterService.nextId("users"),
                request.getFirstName().trim(),
                request.getLastName().trim(),
                email,
                passwordEncoder.encode(request.getPassword()),
                request.getMobileNumber()
        );

        try {
            return toResponse(users.save(user));
        } catch (DuplicateKeyException ex) {
            throw new DuplicateEmailException("An account with this email already exists");
        }
    }

    public List<UserResponse> getAllUsers() {
        return users.findAll().stream()
                .map(this::toResponse)
                .toList();
    }

    public UserResponse getUserById(Integer id) {
        return toResponse(findUser(id));
    }

    public UserResponse updateUser(Integer id, UpdateUserRequest request) {
        User user = findUser(id);
        String email = normalizeEmail(request.getEmail());

        boolean emailUsedByAnotherUser = users.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getId().equals(id))
                .isPresent();
        if (emailUsedByAnotherUser) {
            throw new DuplicateEmailException("That email is already used by another user");
        }

        user.setFirstName(request.getFirstName().trim());
        user.setLastName(request.getLastName().trim());
        user.setEmail(email);
        user.setMobileNumber(request.getMobileNumber());

        try {
            return toResponse(users.save(user));
        } catch (DuplicateKeyException ex) {
            throw new DuplicateEmailException("That email is already used by another user");
        }
    }

    public void deleteUser(Integer id) {
        User user = findUser(id);
        users.delete(user);
    }

    private User findUser(Integer id) {
        return users.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getFirstName(),
                user.getLastName(),
                user.getEmail(),
                user.getMobileNumber()
        );
    }
}
