package com.growfin.task_management_api.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.entity.IdempotencyKey;
import com.growfin.task_management_api.repository.IdempotencyKeyRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

// POST /api/tasks with an Idempotency-Key header: a retried request never creates a second task.
@Service
public class IdempotencyService {
    private final TaskService taskService;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final ObjectMapper objectMapper;

    public IdempotencyService(TaskService taskService, IdempotencyKeyRepository idempotencyKeyRepository,
                              ObjectMapper objectMapper) {
        this.taskService = taskService;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.objectMapper = objectMapper;
    }

    public TaskResponse createTask(String idempotencyKey, TaskRequest request) {
        String requestHash = fingerprint(request);
        try {
            return taskService.createTaskOnce(request, idempotencyKey, requestHash);
        } catch (DataIntegrityViolationException sameKeyAtTheSameMoment) {
            // Two requests with this key arrived together. The other one saved its key first, and the
            // database rolled this one back, task included. Its key is saved now, so asking again
            // returns its task (or 422 if this body is different).
            return taskService.createTaskOnce(request, idempotencyKey, requestHash);
        }
    }

    // Once an hour, delete keys older than 24 hours so the table does not grow forever.
    @Scheduled(fixedDelay = 1, initialDelay = 1, timeUnit = TimeUnit.HOURS)
    public void deleteExpiredKeys() {
        LocalDateTime cutoff = LocalDateTime.now(ZoneOffset.UTC).minus(IdempotencyKey.LIFETIME);
        idempotencyKeyRepository.deleteCreatedBefore(cutoff);
    }

    // The same body always gives the same 36-character fingerprint, and a different body a different one.
    // The body is first turned back into JSON, so extra spaces or a missing default "status" do not count.
    String fingerprint(TaskRequest request) {
        String json = objectMapper.valueToTree(request).toString();
        return UUID.nameUUIDFromBytes(json.getBytes(StandardCharsets.UTF_8)).toString();
    }
}
