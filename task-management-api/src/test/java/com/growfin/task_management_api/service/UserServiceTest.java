package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.UpdateUserRequest;
import com.growfin.task_management_api.dto.request.UserRequest;
import com.growfin.task_management_api.dto.response.UserResponse;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.exception.ConflictException;
import com.growfin.task_management_api.exception.ResourceNotFoundException;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {
    @Mock
    private UserRepository users;

    @Mock
    private TaskRepository tasks;

    private UserService service;

    @BeforeEach
    void setUp() {
        service = new UserService(users, tasks);
    }

    @Test
    void createTrimsTheNameAndLowercasesTheEmail() {
        // Arrange: the fake repository returns the user it was asked to save.
        UserRequest request = new UserRequest("  Gideon  ", "  GIDEON@GMAIL.COM  ");
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        // Act: run the real service method.
        UserResponse result = service.createUser(request);

        // Assert: check what came back and confirm the duplicate check used normalized email.
        assertEquals("Gideon", result.name());
        assertEquals("gideon@gmail.com", result.email());
        verify(users).existsByEmailIgnoreCase("gideon@gmail.com");
    }

    @Test
    void duplicateEmailStopsCreationBeforeSaving() {
        when(users.existsByEmailIgnoreCase("gideon@gmail.com")).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.createUser(new UserRequest("Gideon", "GIDEON@gmail.com")));

        verify(users, never()).save(any());
    }

    @Test
    void listIncludesSavedUsers() {
        when(users.findAll()).thenReturn(List.of(gideon()));

        List<UserResponse> result = service.getAllUsers();

        assertEquals(1, result.size());
        assertEquals("Gideon", result.get(0).name());
    }

    @Test
    void findsUserById() {
        when(users.findById(1L)).thenReturn(Optional.of(gideon()));

        assertEquals("gideon@gmail.com", service.getUserById(1L).email());
    }

    @Test
    void reportsAnUnknownUserId() {
        when(users.findById(9L)).thenReturn(Optional.empty());

        ResourceNotFoundException error = assertThrows(ResourceNotFoundException.class,
                () -> service.getUserById(9L));

        assertEquals("User not found with ID: 9", error.getMessage());
    }

    @Test
    void findsUserByEmailRegardlessOfCase() {
        when(users.findByEmailIgnoreCase("gideon@gmail.com")).thenReturn(Optional.of(gideon()));

        assertEquals(1L, service.getUserByEmail("GIDEON@GMAIL.COM").id());
    }

    @Test
    void reportsAnUnknownEmail() {
        when(users.findByEmailIgnoreCase("unknown@gmail.com")).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getUserByEmail("unknown@gmail.com"));
    }

    @Test
    void updateCanKeepTheUsersOwnEmail() {
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(users.save(existing)).thenReturn(existing);

        UserResponse result = service.updateUser(1L, new UpdateUserRequest("  Gideon Samuel  ", "GIDEON@gmail.com"));

        assertEquals("Gideon Samuel", result.name());
        assertEquals("gideon@gmail.com", result.email());
        verify(users).existsByEmailIgnoreCaseAndIdNot("gideon@gmail.com", 1L);
    }

    @Test
    void updateRejectsAnEmailThatBelongsToSomeoneElse() {
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(users.existsByEmailIgnoreCaseAndIdNot("ana@gmail.com", 1L)).thenReturn(true);

        assertThrows(ConflictException.class,
                () -> service.updateUser(1L, new UpdateUserRequest("New name", "ana@gmail.com")));

        assertEquals("Gideon", existing.getName());
        assertEquals("gideon@gmail.com", existing.getEmail());
        verify(users, never()).save(any());
    }

    @Test
    void deletesAUserWhoHasNoTasks() {
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(tasks.existsByAssignedToId(1L)).thenReturn(false);

        service.deleteUser(1L);

        verify(users).delete(existing);
    }

    @Test
    void keepsAUserWhoStillHasTasks() {
        when(users.findById(1L)).thenReturn(Optional.of(gideon()));
        when(tasks.existsByAssignedToId(1L)).thenReturn(true);

        assertThrows(ConflictException.class, () -> service.deleteUser(1L));

        verify(users, never()).delete(any());
    }

    @Test
    void updatingAMissingUserDoesNotSaveAnything() {
        when(users.findById(9L)).thenReturn(Optional.empty());
        UpdateUserRequest request = new UpdateUserRequest("Gideon", "gideon@gmail.com");

        assertThrows(ResourceNotFoundException.class, () -> service.updateUser(9L, request));

        verify(users, never()).save(any());
    }

    @Test
    void deletingAMissingUserDoesNotCheckForTasks() {
        when(users.findById(9L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.deleteUser(9L));

        verifyNoInteractions(tasks);
        verify(users, never()).delete(any());
    }

    private User gideon() {
        User user = new User();
        user.setId(1L);
        user.setName("Gideon");
        user.setEmail("gideon@gmail.com");
        return user;
    }
}
