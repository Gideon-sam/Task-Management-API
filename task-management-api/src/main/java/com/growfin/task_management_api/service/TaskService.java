package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskRequest;
import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.response.TaskPageResponse;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.entity.IdempotencyKey;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.exception.ForbiddenException;
import com.growfin.task_management_api.exception.IdempotencyKeyReusedException;
import com.growfin.task_management_api.exception.ResourceNotFoundException;
import com.growfin.task_management_api.mapper.TaskMapper;
import com.growfin.task_management_api.repository.EmailJobRepository;
import com.growfin.task_management_api.repository.IdempotencyKeyRepository;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
@Transactional
public class TaskService {
    // GET /api/tasks returns 20 tasks per page unless "limit" says otherwise, and never more than 100.
    public static final int MAX_PAGE_SIZE = 100;

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;
    private final IdempotencyKeyRepository idempotencyKeyRepository;
    private final EmailJobRepository emailJobRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository,
                       IdempotencyKeyRepository idempotencyKeyRepository, EmailJobRepository emailJobRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
        this.idempotencyKeyRepository = idempotencyKeyRepository;
        this.emailJobRepository = emailJobRepository;
    }

    // Outbox pattern: the task and its email job are saved in the same transaction, so either both are
    // saved or neither is. The email itself is sent later by EmailWorker, never during this request.

    public TaskResponse createTask(TaskRequest request) {
        User assignee = findUser(request.getAssignedUserId());
        Task task = new Task();
        task.updateDetails(request.getTitle(), request.getDescription(), request.getDueDate(),
                request.getStatus(), request.getPriority(), assignee);
        LocalDateTime now = currentUtcTime();
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        Task saved = taskRepository.save(task);
        emailJobRepository.save(EmailJob.forNewTask(saved, now));
        return TaskMapper.toResponse(saved);
    }

    // Creates the task only the first time a client sends this Idempotency-Key.
    // The key row is saved in the same transaction as the task. If another request saved the same key
    // first, the database rejects this row, the whole transaction is rolled back (so this task is not
    // saved either), and IdempotencyService asks again.
    public TaskResponse createTaskOnce(TaskRequest request, String idempotencyKey, String requestHash) {
        LocalDateTime now = currentUtcTime();
        Optional<IdempotencyKey> saved = idempotencyKeyRepository.findById(idempotencyKey);

        if (saved.isPresent() && !saved.get().isExpired(now)) {
            if (!saved.get().getRequestHash().equals(requestHash)) {
                throw new IdempotencyKeyReusedException(
                        "This Idempotency-Key was already used with a different request body");
            }
            // A retry of a request that already worked: answer with the task it created.
            return getTaskById(saved.get().getTaskId());
        }

        TaskResponse created = createTask(request);
        if (saved.isPresent()) {
            // The key is older than 24 hours, so it counts as new. Reuse its row.
            saved.get().reuse(requestHash, created.id(), now);
        } else {
            idempotencyKeyRepository.saveAndFlush(new IdempotencyKey(idempotencyKey, requestHash, created.id(), now));
        }
        return created;
    }

    // One page of tasks, newest first. Ask the database for one task more than the page size:
    // if it comes back, there is another page, and the last task on this page is the cursor for it.
    public TaskPageResponse getTaskPage(TaskStatus status, TaskPriority priority, Long userId, String title,
                                        Long after, int limit) {
        checkUserExists(userId);
        int pageSize = Math.min(limit, MAX_PAGE_SIZE);
        List<Task> found = taskRepository.searchPage(status, priority, userId, normalizeTitle(title),
                after, Limit.of(pageSize + 1));

        boolean hasNextPage = found.size() > pageSize;
        List<Task> page = hasNextPage ? found.subList(0, pageSize) : found;
        String nextCursor = hasNextPage ? page.get(pageSize - 1).getId().toString() : null;
        return new TaskPageResponse(page.stream().map(TaskMapper::toResponse).toList(), nextCursor);
    }

    public List<TaskResponse> getAllTasks(TaskStatus status, TaskPriority priority, Long userId, String title) {
        checkUserExists(userId);
        return taskRepository.search(status, priority, userId, normalizeTitle(title)).stream()
                .map(TaskMapper::toResponse)
                .toList();
    }

    public List<TaskResponse> getTasksByStatus(TaskStatus status) {
        return getAllTasks(status, null, null, null);
    }

    public List<TaskResponse> getTasksByUserId(Long userId) {
        return getAllTasks(null, null, userId, null);
    }

    public TaskResponse getTaskById(Long id) {
        return TaskMapper.toResponse(findTask(id));
    }

    public TaskResponse updateTask(Long id, UpdateTaskRequest request, Long currentUserId) {
        Task task = findTask(id);
        checkOwner(task, currentUserId);
        // Validate the assignee before changing the saved task.
        User assignee = findUser(request.assignedUserId());
        task.updateDetails(request.title(), request.description(), request.dueDate(),
                request.status(), request.priority(), assignee);
        task.setUpdatedAt(currentUtcTime());
        return TaskMapper.toResponse(taskRepository.save(task));
    }

    public TaskResponse updateTaskStatus(Long id, UpdateTaskStatusRequest request, Long currentUserId) {
        Task task = findTask(id);
        checkOwner(task, currentUserId);
        task.setStatus(request.status());
        task.setUpdatedAt(currentUtcTime());
        return TaskMapper.toResponse(taskRepository.save(task));
    }

    public void deleteTask(Long id, Long currentUserId) {
        Task task = findTask(id);
        checkOwner(task, currentUserId);
        taskRepository.delete(task);
    }

    private void checkUserExists(Long userId) {
        if (userId != null && !userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with ID: " + userId);
        }
    }

    // The title filter ignores spaces at either end and upper or lower case. A blank title means no filter.
    private static String normalizeTitle(String title) {
        if (title == null || title.isBlank()) {
            return null;
        }
        return title.strip().toLowerCase(Locale.ROOT);
    }

    // A task belongs to the user it is assigned to. Only that user may change or delete it.
    private void checkOwner(Task task, Long currentUserId) {
        if (!task.getAssignedTo().getId().equals(currentUserId)) {
            throw new ForbiddenException("You can only change or delete your own tasks");
        }
    }

    private LocalDateTime currentUtcTime() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }

    private Task findTask(Long id) {
        return taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found with ID: " + id));
    }

    private User findUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with ID: " + id));
    }
}
