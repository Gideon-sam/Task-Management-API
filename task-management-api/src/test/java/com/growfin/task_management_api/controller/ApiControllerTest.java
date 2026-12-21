package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.request.UpdateTaskStatusRequest;
import com.growfin.task_management_api.dto.request.UpdateUserRequest;
import com.growfin.task_management_api.dto.request.UserRequest;
import com.growfin.task_management_api.dto.response.TaskResponse;
import com.growfin.task_management_api.dto.response.UserResponse;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.security.JsonAuthenticationEntryPoint;
import com.growfin.task_management_api.security.SecurityConfig;
import com.growfin.task_management_api.service.IdempotencyService;
import com.growfin.task_management_api.service.TaskService;
import com.growfin.task_management_api.service.UserService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.JwtRequestPostProcessor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest({UserController.class, TaskController.class})
// Load the real security rules, so these tests also check which requests need a token.
@Import({SecurityConfig.class, JsonAuthenticationEntryPoint.class})
class ApiControllerTest {
    private static final String USERS = "/api/users";
    private static final String TASK_STATUS = "/api/tasks/{id}/status";

    @Autowired
    private MockMvc mvc;

    // Spring gives these mocks to the real controllers in this test.
    @MockitoBean
    private UserService userService;

    @MockitoBean
    private TaskService taskService;

    @MockitoBean
    private IdempotencyService idempotencyService;

    // Required by the security rules. The tests below never call it: jwt() supplies a checked token directly.
    @MockitoBean
    private JwtDecoder jwtDecoder;

    // A request sent by logged-in user 1.
    private static JwtRequestPostProcessor asUser1() {
        return jwt().jwt(token -> token.subject("1"));
    }

    @Test
    void createUserReturns201AndTheNewUsersLocation() throws Exception {
        // Arrange: the service mock supplies the ID a database would normally create.
        when(userService.createUser(any(UserRequest.class)))
                .thenReturn(new UserResponse(1L, "Gideon", "gideon@gmail.com"));

        // Act and assert: send HTTP JSON and check the controller's response.
        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Gideon","email":"gideon@gmail.com","password":"Secret-password-1"}
                        """))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", "/api/users/1"))
                .andExpect(jsonPath("$.id").value(1));

        // Capture the request to check what the controller passed to the service.
        ArgumentCaptor<UserRequest> request = ArgumentCaptor.forClass(UserRequest.class);
        verify(userService).createUser(request.capture());
        assertEquals("Gideon", request.getValue().name());
        assertEquals("gideon@gmail.com", request.getValue().email());
        assertEquals("Secret-password-1", request.getValue().password());
    }

    @Test
    void createUserWithBlankNameDoesNotCallTheService() throws Exception {
        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":" ","email":"gideon@gmail.com","password":"Secret-password-1"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("name: Name must not be blank"));

        verifyNoInteractions(userService);
    }

    @Test
    void updateUserPassesTheIdAndRequestToTheService() throws Exception {
        when(userService.updateUser(eq(1L), any(UpdateUserRequest.class)))
                .thenReturn(new UserResponse(1L, "Gideon Samuel", "gideon@gmail.com"));

        mvc.perform(put(USERS + "/{id}", 1).with(asUser1()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"Gideon Samuel","email":"gideon@gmail.com"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Gideon Samuel"));

        ArgumentCaptor<UpdateUserRequest> request = ArgumentCaptor.forClass(UpdateUserRequest.class);
        verify(userService).updateUser(eq(1L), request.capture());
        assertEquals("Gideon Samuel", request.getValue().name());
        assertEquals("gideon@gmail.com", request.getValue().email());
    }

    @Test
    void statusPatchPassesTheTaskIdAndStatusToTheService() throws Exception {
        UpdateTaskStatusRequest request = new UpdateTaskStatusRequest(TaskStatus.COMPLETED);
        LocalDateTime time = LocalDateTime.of(2026, 12, 13, 12, 0);
        TaskResponse completed = new TaskResponse(7L, "Practice testing", null,
                LocalDate.of(2026, 12, 18), TaskStatus.COMPLETED, TaskPriority.HIGH,
                1L, "Gideon", time, time);
        when(taskService.updateTaskStatus(7L, request, 1L)).thenReturn(completed);

        // The user ID passed to the service comes from the token's "sub" claim.
        mvc.perform(patch(TASK_STATUS, 7).with(asUser1()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"COMPLETED"}
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        verify(taskService).updateTaskStatus(7L, request, 1L);
    }

    @Test
    void invalidStatusDoesNotCallTheService() throws Exception {
        mvc.perform(patch(TASK_STATUS, 7).with(asUser1()).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"DONE"}
                        """))
                .andExpect(status().isBadRequest());

        verifyNoInteractions(taskService);
    }

    @Test
    void requestWithoutATokenGets401WithAJsonBody() throws Exception {
        mvc.perform(patch(TASK_STATUS, 7).contentType(MediaType.APPLICATION_JSON).content("""
                        {"status":"COMPLETED"}
                        """))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string("WWW-Authenticate", "Bearer"))
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Missing, invalid or expired token"))
                .andExpect(jsonPath("$.path").value("/api/tasks/7/status"));

        verifyNoInteractions(taskService);
    }
}
