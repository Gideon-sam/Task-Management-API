package com.growfin.task_management_api.integration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiValidationIT extends ApiTestSupport {
    private static final String USERS = "/api/users";
    private static final String USER_BY_ID = USERS + "/{id}";
    private static final String TASKS = "/api/tasks";

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"name\":\"Gideon\",\"email\":null}",
            "{\"name\":\"Gideon\",\"email\":\"gideon@example.com\"}",
            "{\"name\":42,\"email\":\"gideon@gmail.com\"}",
            "{\"name\":\"Gideon\",\"email\":\"gideon@gmail.com\",\"extra\":true}"
    })
    void rejectsAnInvalidNewUser(String body) throws Exception {
        mvc.perform(post(USERS).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));

        assertEquals(0, users.count());
    }

    @Test
    void fullUserUpdateRequiresEmail() throws Exception {
        long id = createUser("gideon@gmail.com");

        mvc.perform(put(USER_BY_ID, id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"name":"New name"}
                        """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Email must not be blank"));

        assertEquals("Gideon", users.findById(id).orElseThrow().getName());
    }

    @Test
    void rejectsAnInvalidEnumInTheUrl() throws Exception {
        mvc.perform(get(TASKS).param("status", "DONE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", containsString("Allowed values")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/tasks/0", "/api/tasks/abc", "/api/users/search"})
    void rejectsAnInvalidOrMissingParameter(String path) throws Exception {
        mvc.perform(get(path)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/tasks/999", "/api/users/999", "/api/tasks/user/999"})
    void returns404ForAMissingResource(String path) throws Exception {
        mvc.perform(get(path))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value(path))
                .andExpect(jsonPath("$.timestamp").isString());
    }

    @Test
    void rejectsTaskWithUnknownAssignee() throws Exception {
        mvc.perform(post(TASKS).contentType(MediaType.APPLICATION_JSON).content("""
                        {"title":"Prepare review","dueDate":"2026-12-18","assignedUserId":999,"priority":"HIGH"}
                        """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("User not found with ID: 999"));

        assertEquals(0, tasks.count());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"status\":\"DONE\"}",
            "{\"status\":null}",
            "{\"status\":\"COMPLETED\",\"priority\":\"HIGH\"}",
            "{"
    })
    void rejectsInvalidStatusPatch(String body) throws Exception {
        long id = createTask(createUser("gideon@gmail.com"), "Prepare review");

        mvc.perform(patch(TASKS + "/{id}/status", id).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isBadRequest());

        assertEquals("PENDING", tasks.findById(id).orElseThrow().getStatus().name());
    }

    // Expects: HTTP/1.1 405 Method Not Allowed
    //          Allow: GET, PUT, DELETE
    @Test
    void preservesTheAllowedMethodsHeaderFor405() throws Exception {
        mvc.perform(patch(USER_BY_ID, 1))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", containsString("PUT")));
    }

    // The API accepts only application/json, so plain text returns 415.
    @Test
    void rejectsNonJsonContentWith415() throws Exception {
        mvc.perform(post(USERS).contentType(MediaType.TEXT_PLAIN).content("Gideon"))
                .andExpect(status().isUnsupportedMediaType());
    }
}
