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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

/**
 * Business rules for tasks.
 * <p>
 * @Transactional = all changes of the method are saved together,
 * or none of them if an exception is thrown.
 */
@Service
public class TaskService {

    /** Fields a client may sort by, e.g. ?sort=dueDate,asc */
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "title", "status", "dueDate", "createdAt", "updatedAt");

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    /** Create a task for a user. */
    @Transactional
    public TaskResponse createTask(CreateTaskRequest request) {
        User user = findUser(request.userId());

        // status and priority are optional: use the defaults if they are not sent.
        TaskStatus status = request.status();
        if (status == null) {
            status = TaskStatus.TODO;
        }
        TaskPriority priority = request.priority();
        if (priority == null) {
            priority = TaskPriority.MEDIUM;
        }

        Task task = new Task(request.title().trim(), request.description(), status, priority, request.dueDate(), user);
        Task saved = taskRepository.save(task);
        return TaskMapper.toResponse(saved);
    }

    /** Get one task. */
    public TaskResponse getTask(Long id) {
        Task task = findTask(id);
        return TaskMapper.toResponse(task);
    }

    /** Search tasks. Every filter is optional (null = no filter). */
    public PageResponse<TaskResponse> searchTasks(TaskStatus status, TaskPriority priority, Long userId,
                                                  String search, Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);

        // No search text = match every title.
        String searchText = "";
        if (search != null) {
            searchText = search.trim();
        }

        Page<Task> tasks = taskRepository.search(status, priority, userId, searchText, pageable);
        Page<TaskResponse> page = tasks.map(task -> TaskMapper.toResponse(task));
        return PageResponse.from(page);
    }

    /** Get the tasks of one user (404 if the user doesn't exist). */
    public PageResponse<TaskResponse> getTasksOfUser(Long userId, TaskStatus status, Pageable pageable) {
        findUser(userId);
        return searchTasks(status, null, userId, null, pageable);
    }

    /** Update the whole task. The client must send the version it last read. */
    @Transactional
    public TaskResponse updateTask(Long id, UpdateTaskRequest request) {
        Task task = findTask(id);

        // Different version = someone else changed this task after the client read it.
        if (!task.getVersion().equals(request.version())) {
            throw new VersionConflictException("Task", id, request.version(), task.getVersion());
        }

        // The task can be given to another user (reassign) by sending a different userId.
        User user = findUser(request.userId());

        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setStatus(request.status());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());
        task.setUser(user);

        // saveAndFlush = save now, so the response already shows the new version.
        Task saved = taskRepository.saveAndFlush(task);
        return TaskMapper.toResponse(saved);
    }

    /** Change only the status of a task. */
    @Transactional
    public TaskResponse updateTaskStatus(Long id, TaskStatus newStatus) {
        Task task = findTask(id);
        task.setStatus(newStatus);

        Task saved = taskRepository.saveAndFlush(task);
        return TaskMapper.toResponse(saved);
    }

    /** Delete a task. */
    @Transactional
    public void deleteTask(Long id) {
        Task task = findTask(id);
        taskRepository.delete(task);
    }

    /** Find a task (with its user) by id, or throw ResourceNotFoundException (= 404). */
    private Task findTask(Long id) {
        Optional<Task> task = taskRepository.findByIdWithUser(id);
        if (task.isEmpty()) {
            throw new ResourceNotFoundException("Task", id);
        }
        return task.get();
    }

    /** Find a user by id, or throw ResourceNotFoundException (= 404). */
    private User findUser(Long id) {
        Optional<User> user = userRepository.findById(id);
        if (user.isEmpty()) {
            throw new ResourceNotFoundException("User", id);
        }
        return user.get();
    }
}
