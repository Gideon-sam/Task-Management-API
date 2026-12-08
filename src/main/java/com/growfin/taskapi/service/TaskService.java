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
 * Business rules for tasks.
 * <p>
 * @Transactional is on every method that CHANGES data: either all of its
 * changes are saved, or (if it throws an exception) none of them are.
 */
@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "title", "status", "dueDate", "createdAt",
            "updatedAt");

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public TaskResponse createTask(CreateTaskRequest request) {
        User user = findUserOrThrow(request.userId());

        // status and priority are optional. If they are not sent, use the defaults.
        TaskStatus status = request.status();
        if (status == null) {
            status = TaskStatus.TODO;
        }
        TaskPriority priority = request.priority();
        if (priority == null) {
            priority = TaskPriority.MEDIUM;
        }

        Task task = new Task(request.title().trim(), request.description(), status, priority,
                request.dueDate(), user);
        Task saved = taskRepository.save(task);

        log.info("Created task id={} for user id={}", saved.getId(), user.getId());
        return TaskMapper.toResponse(saved);
    }

    public TaskResponse getTask(Long id) {
        return TaskMapper.toResponse(findTaskOrThrow(id));
    }

    /**
     * Search tasks. Every filter is optional: null means "don't filter on this".
     */
    public PageResponse<TaskResponse> searchTasks(TaskStatus status, TaskPriority priority, Long userId,
            String search, Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);

        // No search text means "match every title" ("" matches everything in LIKE).
        String searchText = "";
        if (search != null) {
            searchText = search.trim();
        }

        Page<Task> tasks = taskRepository.search(status, priority, userId, searchText, pageable);
        Page<TaskResponse> page = tasks.map(task -> TaskMapper.toResponse(task)); // entity -> response DTO
        return PageResponse.from(page);
    }

    /**
     * The tasks of one user. 404 if the user doesn't exist (instead of an empty
     * list).
     */
    public PageResponse<TaskResponse> getTasksOfUser(Long userId, TaskStatus status, Pageable pageable) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User", userId);
        }
        return searchTasks(status, null, userId, null, pageable);
    }

    @Transactional
    public TaskResponse updateTask(Long id, UpdateTaskRequest request) {
        Task task = findTaskOrThrow(id);

        // The client sends the version it last read. If it is different now,
        // someone else changed the task in the meantime -> 409, don't overwrite.
        if (!task.getVersion().equals(request.version())) {
            throw new VersionConflictException("Task", id, request.version(), task.getVersion());
        }

        // A different userId means: reassign the task to that user.
        if (!task.getUser().getId().equals(request.userId())) {
            task.setUser(findUserOrThrow(request.userId()));
        }
        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setStatus(request.status());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());

        Task saved = taskRepository.saveAndFlush(task);
        log.info("Updated task id={} newVersion={}", id, saved.getVersion());
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public TaskResponse updateTaskStatus(Long id, TaskStatus newStatus) {
        Task task = findTaskOrThrow(id);
        task.setStatus(newStatus);

        // If the status did not really change, Hibernate sends no UPDATE at all.
        Task saved = taskRepository.saveAndFlush(task);
        log.info("Task id={} status is now {}", id, newStatus);
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public void deleteTask(Long id) {
        Task task = findTaskOrThrow(id);
        taskRepository.delete(task);
        log.info("Deleted task id={}", id);
    }

    /** Loads the task AND its user in one query (see TaskRepository). */
    private Task findTaskOrThrow(Long id) {
        return taskRepository.findByIdWithUser(id)
                .orElseThrow(() -> new ResourceNotFoundException("Task", id));
    }

    private User findUserOrThrow(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }
}
