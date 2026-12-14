package com.training.userregistration.service;

import com.training.userregistration.common.exception.DuplicateEmailException;
import com.training.userregistration.common.exception.ResourceNotFoundException;
import com.training.userregistration.dto.RegisterRequest;
import com.training.userregistration.dto.UpdateUserRequest;
import com.training.userregistration.dto.UserResponse;
import com.training.userregistration.model.User;
import com.training.userregistration.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private MongoCounterService counterService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(users, counterService, passwordEncoder);
    }

    @Test
    void registerSavesUserWithMongoAllocatedIdAndEncodedPassword() {
        RegisterRequest request = registerRequest(" Person@Example.com ");
        when(users.findByEmailIgnoreCase("person@example.com")).thenReturn(Optional.empty());
        when(counterService.nextId("users")).thenReturn(1);
        when(passwordEncoder.encode("password123")).thenReturn("encoded-password");
        when(users.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.register(request);

        assertEquals(1, response.id());
        assertEquals("person@example.com", response.email());
        ArgumentCaptor<User> savedUser = ArgumentCaptor.forClass(User.class);
        verify(users).save(savedUser.capture());
        assertEquals("encoded-password", savedUser.getValue().getPassword());
    }

    @Test
    void crudOperationsReadAndPersistThroughRepository() {
        User user = new User(7, "Old", "Name", "old@example.com", "hash", "1234567890");
        when(users.findAll()).thenReturn(List.of(user));
        when(users.findById(7)).thenReturn(Optional.of(user));
        when(users.findByEmailIgnoreCase("new@example.com")).thenReturn(Optional.empty());
        when(users.save(user)).thenReturn(user);

        assertEquals(1, userService.getAllUsers().size());
        assertEquals(7, userService.getUserById(7).id());

        UpdateUserRequest update = new UpdateUserRequest();
        update.setFirstName("New");
        update.setLastName("Name");
        update.setEmail("new@example.com");
        update.setMobileNumber("1234567890");
        assertEquals("new@example.com", userService.updateUser(7, update).email());

        userService.deleteUser(7);
        verify(users).delete(user);
    }

    @Test
    void registerRejectsAnExistingEmail() {
        when(users.findByEmailIgnoreCase("person@example.com"))
                .thenReturn(Optional.of(new User()));

        assertThrows(DuplicateEmailException.class,
                () -> userService.register(registerRequest("person@example.com")));
    }

    @Test
    void getUserByIdRejectsAnUnknownUser() {
        when(users.findById(99)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> userService.getUserById(99));
    }

    private RegisterRequest registerRequest(String email) {
        RegisterRequest request = new RegisterRequest();
        request.setFirstName("Person");
        request.setLastName("Example");
        request.setEmail(email);
        request.setPassword("password123");
        request.setMobileNumber("1234567890");
        return request;
    }
}
