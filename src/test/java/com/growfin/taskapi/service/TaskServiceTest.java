package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateTaskRequest;
import com.growfin.taskapi.dto.request.UpdateTaskRequest;
import com.growfin.taskapi.dto.response.TaskResponse;
import com.growfin.taskapi.entity.Task;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import com.growfin.taskapi.entity.User;
import com.growfin.taskapi.exception.InvalidRequestException;
import com.growfin.taskapi.exception.ResourceNotFoundException;
import com.growfin.taskapi.exception.VersionConflictException;
import com.growfin.taskapi.repository.TaskRepository;
import com.growfin.taskapi.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit tests for TaskService (no database: repositories are mocks). */
@ExtendWith(MockitoExtension.class)
class TaskServiceTest {

    @Mock
    private TaskRepository taskRepository;

    @Mock
    private UserRepository userRepository;

    @InjectMocks
    private TaskService taskService;

    private final User asha = withId(new User("Asha", "asha@example.com"), 1L, 0L);

    @Test
    void createTask_withoutStatusAndPriority_usesDefaults() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(asha));
        when(taskRepository.save(any(Task.class))).thenAnswer(call -> withId(call.getArgument(0), 10L, 0L));

        CreateTaskRequest request = new CreateTaskRequest("Write tests", null, null, null, null, 1L);
        TaskResponse response = taskService.createTask(request);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.status()).isEqualTo(TaskStatus.TODO);
        assertThat(response.priority()).isEqualTo(TaskPriority.MEDIUM);
        assertThat(response.user().name()).isEqualTo("Asha");
    }

    @Test
    void createTask_forMissingUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        CreateTaskRequest request = new CreateTaskRequest("Write tests", null, null, null, null, 99L);

        assertThatThrownBy(() -> taskService.createTask(request))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("User");
        verify(taskRepository, never()).save(any());
    }

    @Test
    void getTask_whenMissing_throwsNotFound() {
        when(taskRepository.findByIdWithUser(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.getTask(5L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateTask_withOldVersion_throwsVersionConflict() {
        Task stored = withId(newTask(), 10L, 4L);
        when(taskRepository.findByIdWithUser(10L)).thenReturn(Optional.of(stored));

        UpdateTaskRequest request = new UpdateTaskRequest("New title", null, TaskStatus.DONE,
                TaskPriority.HIGH, null, 1L, 3L);

        assertThatThrownBy(() -> taskService.updateTask(10L, request))
                .isInstanceOf(VersionConflictException.class);
        verify(taskRepository, never()).saveAndFlush(any());
    }

    @Test
    void updateTask_withNewUser_reassignsTask() {
        User ravi = withId(new User("Ravi", "ravi@example.com"), 2L, 0L);
        Task stored = withId(newTask(), 10L, 0L);
        when(taskRepository.findByIdWithUser(10L)).thenReturn(Optional.of(stored));
        when(userRepository.findById(2L)).thenReturn(Optional.of(ravi));
        when(taskRepository.saveAndFlush(stored)).thenReturn(stored);

        UpdateTaskRequest request = new UpdateTaskRequest("Write tests", null, TaskStatus.IN_PROGRESS,
                TaskPriority.HIGH, LocalDate.of(2030, 1, 1), 2L, 0L);
        TaskResponse response = taskService.updateTask(10L, request);

        assertThat(response.user().id()).isEqualTo(2L);
        assertThat(response.status()).isEqualTo(TaskStatus.IN_PROGRESS);
    }

    @Test
    void updateTaskStatus_changesOnlyTheStatus() {
        Task stored = withId(newTask(), 10L, 0L);
        when(taskRepository.findByIdWithUser(10L)).thenReturn(Optional.of(stored));
        when(taskRepository.saveAndFlush(stored)).thenReturn(stored);

        TaskResponse response = taskService.updateTaskStatus(10L, TaskStatus.DONE);

        assertThat(response.status()).isEqualTo(TaskStatus.DONE);
        assertThat(response.title()).isEqualTo("Write tests");
    }

    @Test
    void searchTasks_withUnknownSortField_throwsInvalidRequest() {
        PageRequest pageable = PageRequest.of(0, 20, Sort.by("password"));

        assertThatThrownBy(() -> taskService.searchTasks(null, null, null, null, pageable))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("password");
    }

    @Test
    void getTasksOfUser_whenUserMissing_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> taskService.getTasksOfUser(99L, null, PageRequest.of(0, 20)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Task newTask() {
        return new Task("Write tests", null, TaskStatus.TODO, TaskPriority.MEDIUM, null, asha);
    }

    private static <T> T withId(T entity, Long id, Long version) {
        ReflectionTestUtils.setField(entity, "id", id);
        ReflectionTestUtils.setField(entity, "version", version);
        return entity;
    }
}
