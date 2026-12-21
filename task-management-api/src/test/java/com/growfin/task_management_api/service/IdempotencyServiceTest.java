package com.growfin.task_management_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.repository.IdempotencyKeyRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class IdempotencyServiceTest {
    @Mock
    private TaskService taskService;
    @Mock
    private IdempotencyKeyRepository keys;
    private IdempotencyService service;

    @BeforeEach
    void setUp() {
        // A real JSON mapper that understands dates, like the one Spring uses.
        service = new IdempotencyService(taskService, keys, new ObjectMapper().findAndRegisterModules());
    }

    // The task service gets the key and the body's fingerprint.
    @Test
    void passesTheKeyAndTheBodyFingerprintToTheTaskService() {
        TaskRequest request = request("Write report");
        TaskResponse created = task(7L);
        when(taskService.createTaskOnce(request, "key-1", service.fingerprint(request))).thenReturn(created);

        assertSame(created, service.createTask("key-1", request));
    }

    // Two requests with the same key at the same moment: this one lost the race, so the database
    // refused its key row. Asking again finds the winner's key and returns the winner's task.
    @Test
    void asksAgainWhenAnotherRequestSavedTheSameKeyFirst() {
        TaskRequest request = request("Write report");
        TaskResponse winnersTask = task(7L);
        when(taskService.createTaskOnce(eq(request), eq("key-1"), anyString()))
                .thenThrow(new DataIntegrityViolationException("Duplicate entry 'key-1'"))
                .thenReturn(winnersTask);

        assertSame(winnersTask, service.createTask("key-1", request));
        verify(taskService, times(2)).createTaskOnce(eq(request), eq("key-1"), anyString());
    }

    @Test
    void theSameBodyAlwaysHasTheSameFingerprintAndADifferentBodyADifferentOne() {
        String first = service.fingerprint(request("Write report"));

        assertEquals(first, service.fingerprint(request("Write report")));
        assertNotEquals(first, service.fingerprint(request("Write another report")));
        assertEquals(36, first.length());
    }

    // The hourly cleanup deletes keys created more than 24 hours ago.
    @Test
    void cleanupDeletesKeysOlderThan24Hours() {
        LocalDateTime before = LocalDateTime.now(ZoneOffset.UTC).minusHours(24);

        service.deleteExpiredKeys();

        LocalDateTime after = LocalDateTime.now(ZoneOffset.UTC).minusHours(24);
        ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
        verify(keys).deleteCreatedBefore(cutoff.capture());
        assertFalse(cutoff.getValue().isBefore(before));
        assertFalse(cutoff.getValue().isAfter(after));
    }

    private static TaskResponse task(long id) {
        return new TaskResponse(id, "Write report", null, null, null, null, 1L, "Gideon", null, null);
    }

    private static TaskRequest request(String title) {
        TaskRequest request = new TaskRequest();
        request.setTitle(title);
        request.setDueDate(LocalDate.of(2027, 1, 15));
        request.setAssignedUserId(1L);
        request.setPriority(TaskPriority.HIGH);
        return request;
    }
}
