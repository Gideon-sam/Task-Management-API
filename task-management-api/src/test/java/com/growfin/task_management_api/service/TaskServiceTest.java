package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.exception.ForbiddenException;
import com.growfin.task_management_api.exception.ResourceNotFoundException;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;


@ExtendWith(MockitoExtension.class) // Turns on Mockito, so the @Mock fields below become fakes.
class TaskServiceTest {
    // Fixed sample values, so every test uses the same dates.
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 18);
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 12, 0);
    // The logged-in user who owns the sample task (user 1), and a different user.
    private static final Long OWNER = 1L;
    private static final Long SOMEONE_ELSE = 2L;
    @Mock
    private TaskRepository tasks;
    @Mock
    private UserRepository users;
    private TaskService service;

    // Runs before EVERY test: builds a fresh real service and hands it the two fakes.
    @BeforeEach
    void setUp() {
        service = new TaskService(tasks, users);
    }

    // ---------- Creating a task ----------

    // Happy path: a valid request creates the task for the right user.
    @Test
    void createAssignsTheTaskAndSetsItsInitialStatus() {
        // ARRANGE: user 1 exists, and saving a task hands the same task back (like a real save).
        String assigneeName = "Gideon Samuel";
        when(users.findById(1L)).thenReturn(Optional.of(user(1L, assigneeName)));
        when(tasks.save(any(Task.class))).thenAnswer(call -> call.getArgument(0));

        // ACT: create a task from the sample request (its title has extra spaces).
        TaskResponse result = service.createTask(newTaskRequest());

        // ASSERT
        assertEquals("Practice tests", result.title());          // extra spaces were removed
        assertEquals(assigneeName, result.assignedUserName());   // assigned to the right user
        assertEquals(TaskPriority.HIGH, result.priority());      // priority kept
        assertEquals(TaskStatus.PENDING, result.status());       // no status was sent, so it starts as PENDING
        assertEquals(result.createdAt(), result.updatedAt());    // a brand-new task: both times are the same
    }

    // Error path: you cannot create a task for a user who does not exist.
    @Test
    void createRejectsAnUnknownAssignee() {
        // ARRANGE: user 1 does NOT exist (Optional.empty() means "nothing found").
        when(users.findById(1L)).thenReturn(Optional.empty());

        // ACT + ASSERT: creating the task must fail. The API turns this error into 404 Not Found.
        assertThrows(ResourceNotFoundException.class, () -> service.createTask(newTaskRequest()));

        // ASSERT: nothing was saved to the database.
        verify(tasks, never()).save(any());
    }

    // ---------- Reading tasks ----------

    @Test
    void findsTaskById() {
        // ARRANGE: task 7 exists.
        when(tasks.findById(7L)).thenReturn(Optional.of(savedTask()));

        // ACT + ASSERT: asking for task 7 returns task 7.
        assertEquals("Practice tests", service.getTaskById(7L).title());
    }

    @Test
    void reportsAnUnknownTaskId() {
        // ARRANGE: task 7 does not exist.
        when(tasks.findById(7L)).thenReturn(Optional.empty());

        // ACT + ASSERT: asking for it must fail with "not found" (404 in the API).
        assertThrows(ResourceNotFoundException.class, () -> service.getTaskById(7L));
    }

    // ---------- Searching and filtering ----------

    // The service cleans the title before searching: "  PRACTICE  " becomes "practice".
    @Test
    void searchPassesNormalizedTitleAndOtherFiltersToTheRepository() {
        // ARRANGE: user 1 exists, and a search with the CLEANED title finds task 7.
        when(users.existsById(1L)).thenReturn(true);
        when(tasks.search(TaskStatus.PENDING, TaskPriority.HIGH, 1L, "practice"))
                .thenReturn(List.of(savedTask()));

        // ACT: search with a messy title (spaces and capital letters).
        List<TaskResponse> result = service.getAllTasks(TaskStatus.PENDING, TaskPriority.HIGH, 1L, "  PRACTICE  ");

        // ASSERT: task 7 was found, which proves the title was cleaned before the search.
        assertEquals(1, result.size());
        assertEquals(7L, result.get(0).id());
    }

    // A title made only of spaces means "no title filter".
    @Test
    void blankTitleIsTreatedAsAnAbsentFilter() {
        // ARRANGE: a search with no filters at all returns an empty list.
        when(tasks.search(null, null, null, null)).thenReturn(List.of());

        // ACT + ASSERT: searching with title "   " gives the same result as no filters.
        assertTrue(service.getAllTasks(null, null, null, "   ").isEmpty());

        // ASSERT: the database was asked with title = null, not "   ".
        verify(tasks).search(null, null, null, null);
    }

    // Filtering by a user who does not exist is an error, and the task database is not even asked.
    @Test
    void searchRejectsAnUnknownUserBeforeQueryingTasks() {
        // ARRANGE: user 9 does not exist.
        when(users.existsById(9L)).thenReturn(false);

        // ACT + ASSERT: the search must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.getAllTasks(null, null, 9L, null));

        // ASSERT: the task database was never used.
        verifyNoInteractions(tasks);
    }

    @Test
    void listsTasksByStatus() {
        // ARRANGE: a search for PENDING tasks finds task 7.
        when(tasks.search(TaskStatus.PENDING, null, null, null)).thenReturn(List.of(savedTask()));

        // ACT + ASSERT: "give me the PENDING tasks" returns task 7.
        assertEquals(7L, service.getTasksByStatus(TaskStatus.PENDING).get(0).id());
    }

    @Test
    void listsTasksByAssignee() {
        // ARRANGE: user 1 exists and has task 7.
        when(users.existsById(1L)).thenReturn(true);
        when(tasks.search(null, null, 1L, null)).thenReturn(List.of(savedTask()));

        // ACT + ASSERT: "give me user 1's tasks" returns a task that belongs to user 1.
        assertEquals(1L, service.getTasksByUserId(1L).get(0).assignedUserId());
    }

    // ---------- Updating a task ----------

    // PUT (full update): replaces the task's fields, but must keep the original creation time.
    @Test
    void fullUpdateChangesTheTitleAndAssignee() {
        // ARRANGE: task 7 exists, the new user 2 ("Ana") exists, and saving returns the task.
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, "Ana")));
        when(tasks.save(existing)).thenReturn(existing);
        UpdateTaskRequest request = new UpdateTaskRequest("  Run demo  ", "Use the sample data",
                TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, DUE_DATE, 2L);

        // ACT: update task 7.
        TaskResponse result = service.updateTask(7L, request, OWNER);

        // ASSERT
        assertEquals("Run demo", result.title());            // new title, spaces removed
        assertEquals("Ana", result.assignedUserName());      // now assigned to user 2
        assertEquals(TaskPriority.MEDIUM, result.priority()); // new priority
        assertEquals(CREATED_AT, result.createdAt());        // creation time did NOT change
        assertTrue(result.updatedAt().isAfter(CREATED_AT));  // "last updated" time moved forward
    }

    // PATCH (status only): changes the status and nothing else.
    @Test
    void statusUpdateKeepsTheTitleAndMovesTheUpdateTimeForward() {
        // ARRANGE: task 7 exists and saving returns it.
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(tasks.save(existing)).thenReturn(existing);

        // ACT: mark task 7 as COMPLETED.
        TaskResponse result = service.updateTaskStatus(7L, new UpdateTaskStatusRequest(TaskStatus.COMPLETED), OWNER);

        // ASSERT
        assertEquals(TaskStatus.COMPLETED, result.status());  // status changed
        assertEquals("Practice tests", result.title());       // title did NOT change
        assertTrue(result.updatedAt().isAfter(CREATED_AT));   // "last updated" time moved forward
    }

    // ---------- Deleting a task ----------

    @Test
    void deletesTheSelectedTask() {
        // ARRANGE: task 7 exists.
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));

        // ACT: delete task 7.
        service.deleteTask(7L, OWNER);

        // ASSERT: the database was asked to delete exactly that task.
        verify(tasks).delete(existing);
    }

    // ---------- Safety checks: when something is missing, nothing must change ----------

    // If the task does not exist, the service stops at once and never looks up the user.
    @Test
    void fullUpdateChecksThatTheTaskExistsBeforeLookingUpTheAssignee() {
        // ARRANGE: task 7 does not exist.
        when(tasks.findById(7L)).thenReturn(Optional.empty());
        UpdateTaskRequest request = new UpdateTaskRequest("New title", null,
                TaskStatus.PENDING, TaskPriority.HIGH, DUE_DATE, 2L);

        // ACT + ASSERT: the update must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.updateTask(7L, request, OWNER));

        // ASSERT: the user database was never used.
        verifyNoInteractions(users);
    }

    // If the new user does not exist, the task must stay exactly as it was.
    @Test
    void fullUpdateRejectsAMissingAssigneeBeforeChangingTheTask() {
        // ARRANGE: task 7 exists, but the new user 2 does not.
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(users.findById(2L)).thenReturn(Optional.empty());
        UpdateTaskRequest request = new UpdateTaskRequest("New title", null,
                TaskStatus.COMPLETED, TaskPriority.LOW, DUE_DATE, 2L);

        // ACT + ASSERT: the update must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.updateTask(7L, request, OWNER));

        // ASSERT: the task kept its old title and old user, and nothing was saved.
        assertEquals("Practice tests", existing.getTitle());
        assertEquals(1L, existing.getAssignedTo().getId());
        verify(tasks, never()).save(any());
    }

    @Test
    void statusUpdateDoesNotSaveAMissingTask() {
        // ARRANGE: task 7 does not exist.
        when(tasks.findById(7L)).thenReturn(Optional.empty());
        UpdateTaskStatusRequest request = new UpdateTaskStatusRequest(TaskStatus.COMPLETED);

        // ACT + ASSERT: changing its status must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.updateTaskStatus(7L, request, OWNER));

        // ASSERT: nothing was saved.
        verify(tasks, never()).save(any());
    }

    @Test
    void deleteDoesNotCallTheRepositoryDeleteForAMissingTask() {
        // ARRANGE: task 7 does not exist.
        when(tasks.findById(7L)).thenReturn(Optional.empty());

        // ACT + ASSERT: deleting it must fail with "not found".
        assertThrows(ResourceNotFoundException.class, () -> service.deleteTask(7L, OWNER));

        // ASSERT: delete was never called.
        verify(tasks, never()).delete(any());
    }

    // ---------- Ownership: only the user a task is assigned to may change or delete it ----------

    @Test
    void anotherUserCannotReplaceTheTask() {
        // ARRANGE: task 7 belongs to user 1.
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        UpdateTaskRequest request = new UpdateTaskRequest("Taken over", null,
                TaskStatus.PENDING, TaskPriority.LOW, DUE_DATE, SOMEONE_ELSE);

        // ACT + ASSERT: user 2 is refused (403 in the API).
        assertThrows(ForbiddenException.class, () -> service.updateTask(7L, request, SOMEONE_ELSE));

        // ASSERT: the task is unchanged and nothing was saved.
        assertEquals("Practice tests", existing.getTitle());
        verify(tasks, never()).save(any());
    }

    @Test
    void anotherUserCannotChangeTheStatus() {
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));

        assertThrows(ForbiddenException.class, () -> service.updateTaskStatus(7L,
                new UpdateTaskStatusRequest(TaskStatus.COMPLETED), SOMEONE_ELSE));

        assertEquals(TaskStatus.PENDING, existing.getStatus());
        verify(tasks, never()).save(any());
    }

    @Test
    void anotherUserCannotDeleteTheTask() {
        when(tasks.findById(7L)).thenReturn(Optional.of(savedTask()));

        assertThrows(ForbiddenException.class, () -> service.deleteTask(7L, SOMEONE_ELSE));

        verify(tasks, never()).delete(any());
    }

    // ---------- Helpers: sample data used by the tests above ----------

    // A "create task" request, as if sent by a client. The title has extra spaces on purpose.
    private TaskRequest newTaskRequest() {
        TaskRequest request = new TaskRequest();
        request.setTitle("  Practice tests  ");
        request.setDueDate(DUE_DATE);
        request.setAssignedUserId(1L);
        request.setPriority(TaskPriority.HIGH);
        return request;
    }

    // A task that is "already in the database": id 7, PENDING, HIGH priority, belongs to user 1.
    private Task savedTask() {
        Task task = new Task();
        task.setId(7L);
        task.updateDetails("Practice tests", null, DUE_DATE,
                TaskStatus.PENDING, TaskPriority.HIGH, user(1L, "Gideon"));
        task.setCreatedAt(CREATED_AT);
        task.setUpdatedAt(CREATED_AT);
        return task;
    }

    // A user with the given id and name.
    private User user(long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }
}
