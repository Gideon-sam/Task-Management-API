package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateTaskRequest;
import com.growfin.taskapi.dto.request.UpdateTaskRequest;
import com.growfin.taskapi.dto.response.PageResponse;
import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.entity.Task;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.entity.User;
import com.growfin.taskapi.exception.ResourceNotFoundException;
import com.growfin.taskapi.exception.VersionConflictException;
import com.growfin.taskapi.mapper.TaskMapper;
import com.growfin.taskapi.repository.TaskRepository;
import com.growfin.taskapi.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

/**
 * Business rules for tasks. See UserService for how @Transactional works.
 */
@Service
@Transactional(readOnly = true)
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);
    private static final Set<String> SORTABLE_FIELDS =
            Set.of("id", "title", "status", "dueDate", "createdAt", "updatedAt");

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TaskResponse createTask(CreateTaskRequest request) {
        User user = findUserOrThrow(request.userId());

        // status and priority are optional in the request; use sensible defaults.
        TaskStatus status = (request.status() != null) ? request.status() : TaskStatus.TODO;
        TaskPriority priority = (request.priority() != null) ? request.priority() : TaskPriority.MEDIUM;

        Task task = new Task(request.title().trim(), request.description(), status, priority,
                request.dueDate(), user);
        Task saved = taskRepository.save(task);

        log.info("Created task id={} for user id={}", saved.getId(), user.getId());
        return TaskMapper.toResponse(saved);
    }

    public TaskResponse getTask(Long id) {
        return TaskMapper.toResponse(findTaskOrThrow(id));
    }

    /** Search tasks. Every filter is optional; null means "don't filter on this". */
    public PageResponse<TaskResponse> searchTasks(TaskStatus status, TaskPriority priority, Long userId,
                                                  String search, Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);

        String searchText = (search == null) ? "" : search.trim();
        Page<TaskResponse> page = taskRepository
                .search(status, priority, userId, searchText, pageable)
                .map(TaskMapper::toResponse);
        return PageResponse.from(page);
    }

    /** Tasks of one user. Returns 404 if the user doesn't exist (instead of an empty list). */
    public PageResponse<TaskResponse> getTasksOfUser(Long userId, TaskStatus status, Pageable pageable) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User", userId);
        }
        return searchTasks(status, null, userId, null, pageable);
    }

    @Transactional
    public TaskResponse updateTask(Long id, UpdateTaskRequest request) {
        Task task = findTaskOrThrow(id);

        // The client must send the version it last saw. A different version means
        // someone changed the task in the meantime, so we refuse to overwrite it.
        if (!task.getVersion().equals(request.version())) {
            throw new VersionConflictException("Task", id, request.version(), task.getVersion());
        }

        // Reassign the task only if a different user was sent.
        if (!task.getUser().getId().equals(request.userId())) {
            task.setUser(findUserOrThrow(request.userId()));
        }
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setStatus(request.status());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());

        // saveAndFlush runs the UPDATE now, so the response shows the new version.
        Task saved = taskRepository.saveAndFlush(task);
        log.info("Updated task id={} newVersion={}", id, saved.getVersion());
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public TaskResponse updateTaskStatus(Long id, TaskStatus newStatus) {
        Task task = findTaskOrThrow(id);
        if (task.getStatus() == newStatus) {
            return TaskMapper.toResponse(task); // already in that status: nothing to update
        }

        TaskStatus oldStatus = task.getStatus();
        task.setStatus(newStatus);
        Task saved = taskRepository.saveAndFlush(task);

        log.info("Task id={} status changed {} -> {}", id, oldStatus, newStatus);
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public void deleteTask(Long id) {
        Task task = taskRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task", id));
        taskRepository.delete(task);
        log.info("Deleted task id={}", id);
    }

    private Task findTaskOrThrow(Long id) {
        return taskRepository.findByIdWithUser(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
