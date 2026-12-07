package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateUserRequest;
import com.growfin.taskapi.dto.request.UpdateUserRequest;
import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.entity.User;
import com.growfin.taskapi.exception.DuplicateResourceException;
import com.growfin.taskapi.exception.ResourceInUseException;
import com.growfin.taskapi.exception.ResourceNotFoundException;
import com.growfin.taskapi.exception.VersionConflictException;
import com.growfin.taskapi.repository.TaskRepository;
import com.growfin.taskapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for UserService. The repositories are Mockito mocks (fakes), so
 * these tests need no database and run in milliseconds. Each test follows
 * Arrange (set up fakes) / Act (call the method) / Assert (check the result).
 */
@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private TaskRepository taskRepository;

    @InjectMocks
    private UserService userService;

    @Test
    void createUser_savesUserWithLowerCaseEmail() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(call -> withId(call.getArgument(0), 1L, 0L));

        UserResponse response = userService.createUser(new CreateUserRequest(" Asha ", " ASHA@Example.com "));

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Asha");
        assertThat(response.email()).isEqualTo("asha@example.com");
    }

    @Test
    void createUser_whenEmailAlreadyUsed_throwsDuplicate() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.createUser(new CreateUserRequest("Asha", "asha@example.com")))
                .isInstanceOf(DuplicateResourceException.class);
        verify(userRepository, never()).save(any());
    }

    @Test
    void createUser_whenDatabaseRejectsDuplicate_throwsDuplicate() {
        // Simulates two requests racing: the check passed but the UNIQUE constraint fired.
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenThrow(new DataIntegrityViolationException("uk_users_email"));

        assertThatThrownBy(() -> userService.createUser(new CreateUserRequest("Asha", "asha@example.com")))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void getUser_whenMissing_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.getUser(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void updateUser_withOldVersion_throwsVersionConflict() {
        User stored = withId(new User("Asha", "asha@example.com"), 1L, 3L); // current version is 3
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));

        UpdateUserRequest request = new UpdateUserRequest("Asha K", "asha@example.com", 2L); // client has version 2

        assertThatThrownBy(() -> userService.updateUser(1L, request))
                .isInstanceOf(VersionConflictException.class);
        verify(userRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateUser_whenEmailTakenByAnotherUser_throwsDuplicate() {
        User stored = withId(new User("Asha", "asha@example.com"), 1L, 0L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(userRepository.existsByEmail("ravi@example.com")).thenReturn(true);

        UpdateUserRequest request = new UpdateUserRequest("Asha", "ravi@example.com", 0L);

        assertThatThrownBy(() -> userService.updateUser(1L, request))
                .isInstanceOf(DuplicateResourceException.class);
    }

    @Test
    void updateUser_keepingOwnEmail_doesNotCheckForDuplicates() {
        User stored = withId(new User("Asha", "asha@example.com"), 1L, 0L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(userRepository.saveAndFlush(stored)).thenReturn(stored);

        userService.updateUser(1L, new UpdateUserRequest("Asha Kumar", "ASHA@example.com", 0L));

        verify(userRepository, never()).existsByEmail(any());
        assertThat(stored.getName()).isEqualTo("Asha Kumar");
    }

    @Test
    void deleteUser_whenUserStillHasTasks_throwsResourceInUse() {
        User stored = withId(new User("Asha", "asha@example.com"), 1L, 0L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(taskRepository.existsByUserId(1L)).thenReturn(true);

        assertThatThrownBy(() -> userService.deleteUser(1L))
                .isInstanceOf(ResourceInUseException.class);
        verify(userRepository, never()).delete(any());
    }

    @Test
    void deleteUser_withoutTasks_deletesIt() {
        User stored = withId(new User("Asha", "asha@example.com"), 1L, 0L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(stored));
        when(taskRepository.existsByUserId(1L)).thenReturn(false);

        userService.deleteUser(1L);

        verify(userRepository).delete(stored);
    }

    /** In real life the database sets id and version. In a unit test we set them ourselves. */
    private static User withId(User user, Long id, Long version) {
        ReflectionTestUtils.setField(user, "id", id);
        ReflectionTestUtils.setField(user, "version", version);
        return user;
    }
}
