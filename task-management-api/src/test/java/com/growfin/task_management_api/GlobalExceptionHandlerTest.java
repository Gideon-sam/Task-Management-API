package com.growfin.task_management_api;

import com.growfin.task_management_api.controller.TaskController;
import com.growfin.task_management_api.dto.request.TaskRequest;
import com.growfin.task_management_api.exception.GlobalExceptionHandler;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.MethodParameter;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class GlobalExceptionHandlerTest {
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/tasks");

    @Test
    void hidesDatabaseDetailsInAConflictResponse() {
        var error = new DataIntegrityViolationException("Internal database constraint name");

        var result = handler.handleDatabaseConflict(error, request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getMessage())
                .contains("Email must be unique")
                .doesNotContain("Internal database constraint name");
    }

    @Test
    void logsTheStackTraceAndReturnsAGenericMessage(CapturedOutput output) {
        var cause = new IllegalArgumentException("Internal database detail");
        var failure = new IllegalStateException("Unable to save task", cause);

        var result = handler.handleUnexpected(failure, request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getMessage()).isEqualTo("An unexpected error occurred. Please try again later");
        assertThat(output.getAll()).contains("HTTP 500 | POST /api/tasks",
                "IllegalStateException: Unable to save task",
                "IllegalArgumentException: Internal database detail",
                "at com.growfin.task_management_api.GlobalExceptionHandlerTest");
    }

    @Test
    void hidesDetailsOfSpringServerErrorsAsWell() {
        var error = new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Internal service name");

        var result = handler.handleUnexpected(error, request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getMessage()).doesNotContain("Internal service name");
    }

    @Test
    void includesAValidationErrorThatAppliesToTheWholeBody() throws NoSuchMethodException {
        var binding = new BeanPropertyBindingResult(new TaskRequest(), "task");
        binding.reject("conflictingFields", "The request fields conflict");
        var method = TaskController.class.getMethod("createTask", TaskRequest.class, java.util.UUID.class);
        var error = new MethodArgumentNotValidException(new MethodParameter(method, 0), binding);

        var result = handler.handleValidation(error, request);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(result.getBody()).isNotNull();
        assertThat(result.getBody().getMessage()).isEqualTo("The request fields conflict");
    }
}
