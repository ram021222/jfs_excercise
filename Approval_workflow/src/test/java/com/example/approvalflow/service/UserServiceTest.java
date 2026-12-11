package com.example.approvalflow.service;

import com.example.approvalflow.dto.CreateUserDto;
import com.example.approvalflow.dto.UserResponseDto;
import com.example.approvalflow.enums.Role;
import com.example.approvalflow.exception.BadRequestException;
import com.example.approvalflow.exception.DuplicateResourceException;
import com.example.approvalflow.exception.ResourceNotFoundException;
import com.example.approvalflow.model.User;
import com.example.approvalflow.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(userRepository);
    }

    @Test
    void listUsersMapsSafeDtoWithoutPasswordHash() {
        User asha = new User();
        asha.setId("6744b0a1f1a2b3c4d5e6f004");
        asha.setName("Asha Nair");
        asha.setEmail("asha@approvalflow.test");
        asha.setPasswordHash("$2a$10$secret");
        asha.setRole(Role.USER);
        asha.setActive(true);
        asha.setActiveRequestCount(1);

        when(userRepository.findByEmailIsNotNull()).thenReturn(List.of(asha));

        List<UserResponseDto> result = userService.listUsers();
        assertEquals(1, result.size());
        assertEquals("Asha Nair", result.get(0).name());
        assertEquals(Role.USER, result.get(0).role());
        assertTrue(result.get(0).active());
    }

    @Test
    void createUserHashesPasswordAndNormalizesEmail() {
        when(userRepository.existsByEmail("new@approvalflow.test")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId("6744b0a1f1a2b3c4d5e6f099");
            return u;
        });

        UserResponseDto created = userService.createUser(
                new CreateUserDto("New User", "NEW@ApprovalFlow.test", "secret123", Role.USER));

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("new@approvalflow.test", captor.getValue().getEmail());
        assertNotEquals("secret123", captor.getValue().getPasswordHash());
        assertTrue(captor.getValue().getPasswordHash().startsWith("pbkdf2$"));
        assertEquals("6744b0a1f1a2b3c4d5e6f099", created.id());
    }

    @Test
    void createUserRejectsDuplicateEmail() {
        when(userRepository.existsByEmail("asha@approvalflow.test")).thenReturn(true);
        assertThrows(DuplicateResourceException.class, () ->
                userService.createUser(new CreateUserDto("Asha", "asha@approvalflow.test", "secret123", Role.USER)));
    }

    @Test
    void requireActiveUserRejectsInactiveAndMissingUsers() {
        User inactive = new User();
        inactive.setId("6744b0a1f1a2b3c4d5e6f007");
        inactive.setEmail("suresh@approvalflow.test");
        inactive.setActive(false);

        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f007")).thenReturn(Optional.of(inactive));
        when(userRepository.findById("missing")).thenReturn(Optional.empty());

        assertThrows(BadRequestException.class,
                () -> userService.requireActiveUser("6744b0a1f1a2b3c4d5e6f007", "Creator"));
        assertThrows(ResourceNotFoundException.class,
                () -> userService.requireActiveUser("missing", "Creator"));
    }

    @Test
    void updateActiveStatusUpdatesFlagAndVersion() {
        User user = new User();
        user.setId("6744b0a1f1a2b3c4d5e6f004");
        user.setName("Asha Nair");
        user.setEmail("asha@approvalflow.test");
        user.setRole(Role.USER);
        user.setActive(true);
        user.setVersion(0);

        when(userRepository.findById("6744b0a1f1a2b3c4d5e6f004")).thenReturn(Optional.of(user));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponseDto updated = userService.updateActiveStatus("6744b0a1f1a2b3c4d5e6f004", false);
        assertFalse(updated.active());
        assertEquals(1, user.getVersion());
    }
}
