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

/*
 * UNIT TESTS FOR UserService
 *
 * UserService holds the business rules for users. These tests check those rules WITHOUT a real database.
 * Instead of real repositories, Mockito gives the service fake ones ("mocks"). A mock answers only what
 * the test tells it to, using when(...).thenReturn(...).
 *
 * Every test has three steps:
 *   1. ARRANGE - tell the fakes what to answer
 *   2. ACT     - call the real service method
 *   3. ASSERT  - check the result (assertEquals, assertThrows) or what the fakes were asked (verify)
 *
 * Words used below:
 *   assertEquals(expected, actual) - the two values must be equal, otherwise the test fails
 *   assertThrows(Error, () -> ...) - the code must throw that error
 *   verify(mock).method(...)       - the fake WAS asked to do this
 *   verify(mock, never())...       - the fake was NEVER asked to do this (for example, nothing was saved)
 *   verifyNoInteractions(mock)     - the fake was not used at all
 */
@ExtendWith(MockitoExtension.class) // Turns on Mockito, so the @Mock fields below become fakes.
class UserServiceTest {
    // A fake user database.
    @Mock
    private UserRepository users;

    // A fake task database (the service uses it to check whether a user still has tasks).
    @Mock
    private TaskRepository tasks;

    // The REAL service being tested.
    private UserService service;

    // Runs before EVERY test: builds a fresh real service and hands it the two fakes.
    @BeforeEach
    void setUp() {
        service = new UserService(users, tasks);
    }

    // ---------- Creating a user ----------

    // Happy path: the name is trimmed and the email is made lower case before saving.
    @Test
    void createTrimsTheNameAndLowercasesTheEmail() {
        // Arrange: the fake repository returns the user it was asked to save.
        UserRequest request = new UserRequest("  Gideon  ", "  GIDEON@GMAIL.COM  ");
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));

        // Act: run the real service method.
        UserResponse result = service.createUser(request);

        // Assert: check what came back and confirm the duplicate check used normalized email.
        assertEquals("Gideon", result.name());              // spaces removed from the name
        assertEquals("gideon@gmail.com", result.email());   // spaces removed, all lower case
        verify(users).existsByEmailIgnoreCase("gideon@gmail.com"); // the duplicate check used the cleaned email
    }

    // Error path: two users cannot have the same email.
    @Test
    void duplicateEmailStopsCreationBeforeSaving() {
        // ARRANGE: the database says this email is already used.
        when(users.existsByEmailIgnoreCase("gideon@gmail.com")).thenReturn(true);

        // ACT + ASSERT: creating the user must fail. The API turns this error into 409 Conflict.
        assertThrows(ConflictException.class,
                () -> service.createUser(new UserRequest("Gideon", "GIDEON@gmail.com")));

        // ASSERT: nothing was saved.
        verify(users, never()).save(any());
    }

    // ---------- Reading users ----------

    @Test
    void listIncludesSavedUsers() {
        // ARRANGE: the database holds one user.
        when(users.findAll()).thenReturn(List.of(gideon()));

        // ACT: ask for all users.
        List<UserResponse> result = service.getAllUsers();

        // ASSERT: exactly that one user comes back.
        assertEquals(1, result.size());
        assertEquals("Gideon", result.get(0).name());
    }

    @Test
    void findsUserById() {
        // ARRANGE: user 1 exists.
        when(users.findById(1L)).thenReturn(Optional.of(gideon()));

        // ACT + ASSERT: asking for user 1 returns user 1.
        assertEquals("gideon@gmail.com", service.getUserById(1L).email());
    }

    @Test
    void reportsAnUnknownUserId() {
        // ARRANGE: user 9 does not exist (Optional.empty() means "nothing found").
        when(users.findById(9L)).thenReturn(Optional.empty());

        // ACT + ASSERT: asking for user 9 must fail with "not found" (404 in the API).
        ResourceNotFoundException error = assertThrows(ResourceNotFoundException.class,
                () -> service.getUserById(9L));

        // ASSERT: the error message tells the client which id was missing.
        assertEquals("User not found with ID: 9", error.getMessage());
    }

    // Email search ignores upper and lower case.
    @Test
    void findsUserByEmailRegardlessOfCase() {
        // ARRANGE: the database finds the user by the lower-case email.
        when(users.findByEmailIgnoreCase("gideon@gmail.com")).thenReturn(Optional.of(gideon()));

        // ACT + ASSERT: searching with capital letters still finds user 1.
        assertEquals(1L, service.getUserByEmail("GIDEON@GMAIL.COM").id());
    }

    @Test
    void reportsAnUnknownEmail() {
        // ARRANGE: no user has this email.
        when(users.findByEmailIgnoreCase("unknown@gmail.com")).thenReturn(Optional.empty());

        // ACT + ASSERT: the search must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.getUserByEmail("unknown@gmail.com"));
    }

    // ---------- Updating a user ----------

    // A user may keep their own email when changing their name. That is not a "duplicate".
    @Test
    void updateCanKeepTheUsersOwnEmail() {
        // ARRANGE: user 1 exists and saving returns it.
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(users.save(existing)).thenReturn(existing);

        // ACT: change the name, keep the same email (written in capitals).
        UserResponse result = service.updateUser(1L, new UpdateUserRequest("  Gideon Samuel  ", "GIDEON@gmail.com"));

        // ASSERT
        assertEquals("Gideon Samuel", result.name());       // new name, spaces removed
        assertEquals("gideon@gmail.com", result.email());   // email cleaned to lower case
        // The duplicate check looked for OTHER users (id not 1) with this email.
        verify(users).existsByEmailIgnoreCaseAndIdNot("gideon@gmail.com", 1L);
    }

    // A user cannot take an email that belongs to someone else.
    @Test
    void updateRejectsAnEmailThatBelongsToSomeoneElse() {
        // ARRANGE: user 1 exists, and another user already has "ana@gmail.com".
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(users.existsByEmailIgnoreCaseAndIdNot("ana@gmail.com", 1L)).thenReturn(true);

        // ACT + ASSERT: the update must fail with "conflict" (409 in the API).
        assertThrows(ConflictException.class,
                () -> service.updateUser(1L, new UpdateUserRequest("New name", "ana@gmail.com")));

        // ASSERT: user 1 kept the old name and email, and nothing was saved.
        assertEquals("Gideon", existing.getName());
        assertEquals("gideon@gmail.com", existing.getEmail());
        verify(users, never()).save(any());
    }

    // ---------- Deleting a user ----------

    @Test
    void deletesAUserWhoHasNoTasks() {
        // ARRANGE: user 1 exists and has no tasks.
        User existing = gideon();
        when(users.findById(1L)).thenReturn(Optional.of(existing));
        when(tasks.existsByAssignedToId(1L)).thenReturn(false);

        // ACT: delete user 1.
        service.deleteUser(1L);

        // ASSERT: the database was asked to delete exactly that user.
        verify(users).delete(existing);
    }

    // Business rule: a user who still has tasks cannot be deleted.
    @Test
    void keepsAUserWhoStillHasTasks() {
        // ARRANGE: user 1 exists and still has tasks.
        when(users.findById(1L)).thenReturn(Optional.of(gideon()));
        when(tasks.existsByAssignedToId(1L)).thenReturn(true);

        // ACT + ASSERT: deleting must fail with "conflict" (409 in the API).
        assertThrows(ConflictException.class, () -> service.deleteUser(1L));

        // ASSERT: delete was never called.
        verify(users, never()).delete(any());
    }

    // ---------- Safety checks: when the user is missing, nothing must change ----------

    @Test
    void updatingAMissingUserDoesNotSaveAnything() {
        // ARRANGE: user 9 does not exist.
        when(users.findById(9L)).thenReturn(Optional.empty());
        UpdateUserRequest request = new UpdateUserRequest("Gideon", "gideon@gmail.com");

        // ACT + ASSERT: the update must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.updateUser(9L, request));

        // ASSERT: nothing was saved.
        verify(users, never()).save(any());
    }

    @Test
    void deletingAMissingUserDoesNotCheckForTasks() {
        // ARRANGE: user 9 does not exist.
        when(users.findById(9L)).thenReturn(Optional.empty());

        // ACT + ASSERT: deleting must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.deleteUser(9L));

        // ASSERT: the task database was never asked, and delete was never called.
        verifyNoInteractions(tasks);
        verify(users, never()).delete(any());
    }

    // ---------- Helper: sample data used by the tests above ----------

    // A user who is "already in the database": id 1, name Gideon, email gideon@gmail.com.
    private User gideon() {
        User user = new User();
        user.setId(1L);
        user.setName("Gideon");
        user.setEmail("gideon@gmail.com");
        return user;
    }
}
