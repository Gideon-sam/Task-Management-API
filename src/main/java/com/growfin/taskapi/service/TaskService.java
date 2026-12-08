package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateTaskRequest;
import com.growfin.taskapi.dto.request.UpdateTaskRequest;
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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class TaskService {

    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    /** Creates a task. A missing status or priority gets its default value. */
    @Transactional
    public TaskResponse createTask(CreateTaskRequest request) {
        User user = findUser(request.userId());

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

    public TaskResponse getTask(Long id) {
        Task task = findTask(id);
        return TaskMapper.toResponse(task);
    }

    /** Returns the tasks that match every given filter. A null filter is ignored. */
    public List<TaskResponse> searchTasks(TaskStatus status, TaskPriority priority, Long userId, String search) {
        String searchText = "";
        if (search != null) {
            searchText = search.trim();
        }

        List<Task> tasks = taskRepository.search(status, priority, userId, searchText);

        List<TaskResponse> result = new ArrayList<>();
        for (Task task : tasks) {
            result.add(TaskMapper.toResponse(task));
        }
        return result;
    }

    public List<TaskResponse> getTasksOfUser(Long userId, TaskStatus status) {
        findUser(userId);
        return searchTasks(status, null, userId, null);
    }

    /** Replaces a task. Rejects the update if the client's version is out of date. */
    @Transactional
    public TaskResponse updateTask(Long id, UpdateTaskRequest request) {
        Task task = findTask(id);

        if (!task.getVersion().equals(request.version())) {
            throw new VersionConflictException("Task", id, request.version(), task.getVersion());
        }

        User user = findUser(request.userId());

        task.setTitle(request.title().trim());
        task.setDescription(request.description());
        task.setStatus(request.status());
        task.setPriority(request.priority());
        task.setDueDate(request.dueDate());
        task.setUser(user);

        Task saved = taskRepository.saveAndFlush(task);
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public TaskResponse updateTaskStatus(Long id, TaskStatus newStatus) {
        Task task = findTask(id);
        task.setStatus(newStatus);

        Task saved = taskRepository.saveAndFlush(task);
        return TaskMapper.toResponse(saved);
    }

    @Transactional
    public void deleteTask(Long id) {
        Task task = findTask(id);
        taskRepository.delete(task);
    }

    private Task findTask(Long id) {
        Optional<Task> task = taskRepository.findByIdWithUser(id);
        if (task.isEmpty()) {
            throw new ResourceNotFoundException("Task", id);
        }
        return task.get();
    }

    private User findUser(Long id) {
        Optional<User> user = userRepository.findById(id);
        if (user.isEmpty()) {
            throw new ResourceNotFoundException("User", id);
        }
        return user.get();
    }
}
