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
import com.growfin.task_management_api.mapper.TaskMapper;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class TaskService {
    private final TaskRepository taskRepository;
    private final UserRepository userRepository;

    public TaskService(TaskRepository taskRepository, UserRepository userRepository) {
        this.taskRepository = taskRepository;
        this.userRepository = userRepository;
    }

    public TaskResponse createTask(TaskRequest request) {
        User assignee = findUser(request.getAssignedUserId());
        Task task = new Task();
        task.updateDetails(request.getTitle(), request.getDescription(), request.getDueDate(),
                request.getStatus(), request.getPriority(), assignee);
        LocalDateTime now = currentUtcTime();
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return TaskMapper.toResponse(taskRepository.save(task));
    }

    public List<TaskResponse> getAllTasks(TaskStatus status, TaskPriority priority, Long userId, String title) {
        if (userId != null && !userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found with ID: " + userId);
        }
        if (title == null || title.isBlank()) {
            title = null;
        } else {
            title = title.strip().toLowerCase(Locale.ROOT);
        }
        return taskRepository.search(status, priority, userId, title).stream()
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
