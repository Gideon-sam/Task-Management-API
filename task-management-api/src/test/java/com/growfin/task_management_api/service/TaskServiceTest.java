package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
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

@ExtendWith(MockitoExtension.class)
class TaskServiceTest {
    private static final LocalDate DUE_DATE = LocalDate.of(2026, 12, 18);
    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 1, 1, 12, 0);

    @Mock
    private TaskRepository tasks;

    @Mock
    private UserRepository users;

    private TaskService service;

    @BeforeEach
    void setUp() {
        service = new TaskService(tasks, users);
    }

    @Test
    void createAssignsTheTaskAndSetsItsInitialStatus() {
        String assigneeName = "Gideon Samuel";
        when(users.findById(1L)).thenReturn(Optional.of(user(1L, assigneeName)));
        when(tasks.save(any(Task.class))).thenAnswer(call -> call.getArgument(0));

        TaskResponse result = service.createTask(newTaskRequest());

        assertEquals("Practice tests", result.title());
        assertEquals(assigneeName, result.assignedUserName());
        assertEquals(TaskPriority.HIGH, result.priority());
        assertEquals(TaskStatus.PENDING, result.status());
        assertEquals(result.createdAt(), result.updatedAt());
    }

    @Test
    void createRejectsAnUnknownAssignee() {
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.createTask(newTaskRequest()));

        verify(tasks, never()).save(any());
    }

    @Test
    void findsTaskById() {
        when(tasks.findById(7L)).thenReturn(Optional.of(savedTask()));

        assertEquals("Practice tests", service.getTaskById(7L).title());
    }

    @Test
    void reportsAnUnknownTaskId() {
        when(tasks.findById(7L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.getTaskById(7L));
    }

    @Test
    void searchPassesNormalizedTitleAndOtherFiltersToTheRepository() {
        when(users.existsById(1L)).thenReturn(true);
        when(tasks.search(TaskStatus.PENDING, TaskPriority.HIGH, 1L, "practice"))
                .thenReturn(List.of(savedTask()));

        List<TaskResponse> result = service.getAllTasks(TaskStatus.PENDING, TaskPriority.HIGH, 1L, "  PRACTICE  ");

        assertEquals(1, result.size());
        assertEquals(7L, result.get(0).id());
    }

    @Test
    void blankTitleIsTreatedAsAnAbsentFilter() {
        when(tasks.search(null, null, null, null)).thenReturn(List.of());

        assertTrue(service.getAllTasks(null, null, null, "   ").isEmpty());

        verify(tasks).search(null, null, null, null);
    }

    @Test
    void searchRejectsAnUnknownUserBeforeQueryingTasks() {
        when(users.existsById(9L)).thenReturn(false);

        assertThrows(ResourceNotFoundException.class, () -> service.getAllTasks(null, null, 9L, null));

        verifyNoInteractions(tasks);
    }

    @Test
    void listsTasksByStatus() {
        when(tasks.search(TaskStatus.PENDING, null, null, null)).thenReturn(List.of(savedTask()));

        assertEquals(7L, service.getTasksByStatus(TaskStatus.PENDING).get(0).id());
    }

    @Test
    void listsTasksByAssignee() {
        when(users.existsById(1L)).thenReturn(true);
        when(tasks.search(null, null, 1L, null)).thenReturn(List.of(savedTask()));

        assertEquals(1L, service.getTasksByUserId(1L).get(0).assignedUserId());
    }

    @Test
    void fullUpdateChangesTheTitleAndAssignee() {
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(users.findById(2L)).thenReturn(Optional.of(user(2L, "Ana")));
        when(tasks.save(existing)).thenReturn(existing);
        UpdateTaskRequest request = new UpdateTaskRequest("  Run demo  ", "Use the sample data",
                TaskStatus.IN_PROGRESS, TaskPriority.MEDIUM, DUE_DATE, 2L);

        TaskResponse result = service.updateTask(7L, request);

        assertEquals("Run demo", result.title());
        assertEquals("Ana", result.assignedUserName());
        assertEquals(TaskPriority.MEDIUM, result.priority());
        assertEquals(CREATED_AT, result.createdAt());
    }

    @Test
    void statusUpdateKeepsTheTitleAndMovesTheUpdateTimeForward() {
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(tasks.save(existing)).thenReturn(existing);

        TaskResponse result = service.updateTaskStatus(7L, new UpdateTaskStatusRequest(TaskStatus.COMPLETED));

        assertEquals(TaskStatus.COMPLETED, result.status());
        assertEquals("Practice tests", result.title());
        assertTrue(result.updatedAt().isAfter(CREATED_AT));
    }

    @Test
    void deletesTheSelectedTask() {
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));

        service.deleteTask(7L);

        verify(tasks).delete(existing);
    }

    @Test
    void fullUpdateChecksThatTheTaskExistsBeforeLookingUpTheAssignee() {
        when(tasks.findById(7L)).thenReturn(Optional.empty());
        UpdateTaskRequest request = new UpdateTaskRequest("New title", null,
                TaskStatus.PENDING, TaskPriority.HIGH, DUE_DATE, 2L);

        assertThrows(ResourceNotFoundException.class, () -> service.updateTask(7L, request));

        verifyNoInteractions(users);
    }

    @Test
    void fullUpdateRejectsAMissingAssigneeBeforeChangingTheTask() {
        Task existing = savedTask();
        when(tasks.findById(7L)).thenReturn(Optional.of(existing));
        when(users.findById(2L)).thenReturn(Optional.empty());
        UpdateTaskRequest request = new UpdateTaskRequest("New title", null,
                TaskStatus.COMPLETED, TaskPriority.LOW, DUE_DATE, 2L);

        assertThrows(ResourceNotFoundException.class, () -> service.updateTask(7L, request));

        assertEquals("Practice tests", existing.getTitle());
        assertEquals(1L, existing.getAssignedTo().getId());
        verify(tasks, never()).save(any());
    }

    @Test
    void statusUpdateDoesNotSaveAMissingTask() {
        when(tasks.findById(7L)).thenReturn(Optional.empty());
        UpdateTaskStatusRequest request = new UpdateTaskStatusRequest(TaskStatus.COMPLETED);

        assertThrows(ResourceNotFoundException.class, () -> service.updateTaskStatus(7L, request));

        verify(tasks, never()).save(any());
    }

    @Test
    void deleteDoesNotCallTheRepositoryDeleteForAMissingTask() {
        when(tasks.findById(7L)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () -> service.deleteTask(7L));

        verify(tasks, never()).delete(any());
    }

    private TaskRequest newTaskRequest() {
        TaskRequest request = new TaskRequest();
        request.setTitle("  Practice tests  ");
        request.setDueDate(DUE_DATE);
        request.setAssignedUserId(1L);
        request.setPriority(TaskPriority.HIGH);
        return request;
    }

    private Task savedTask() {
        Task task = new Task();
        task.setId(7L);
        task.updateDetails("Practice tests", null, DUE_DATE,
                TaskStatus.PENDING, TaskPriority.HIGH, user(1L, "Gideon"));
        task.setCreatedAt(CREATED_AT);
        task.setUpdatedAt(CREATED_AT);
        return task;
    }

    private User user(long id, String name) {
        User user = new User();
        user.setId(id);
        user.setName(name);
        return user;
    }
}
