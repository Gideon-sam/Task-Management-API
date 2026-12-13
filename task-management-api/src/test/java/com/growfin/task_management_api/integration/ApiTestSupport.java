package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.growfin.task_management_api.repository.TaskRepository;
import com.growfin.task_management_api.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(useMainMethod = SpringBootTest.UseMainMethod.ALWAYS)
@AutoConfigureMockMvc
@ActiveProfiles("test")
abstract class ApiTestSupport {
    @Autowired
    MockMvc mvc;

    @Autowired
    UserRepository users;

    @Autowired
    TaskRepository tasks;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void emptyDatabase() {
        // Tasks refer to users, so clear tasks first.
        tasks.deleteAllInBatch();
        users.deleteAllInBatch();
    }

    long createUser(String email) throws Exception {
        String body = json.createObjectNode().put("name", "Gideon").put("email", email).toString();
        String response = mvc.perform(post("/api/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return json.readTree(response).get("id").asLong();
    }

    long createTask(long userId, String title) throws Exception {
        return createTask(taskBody(userId, title));
    }

    long createTask(ObjectNode body) throws Exception {
        String response = mvc.perform(post("/api/tasks").contentType(MediaType.APPLICATION_JSON)
                        .content(body.toString()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        return json.readTree(response).get("id").asLong();
    }

    ObjectNode taskBody(long userId, String title) {
        return json.createObjectNode()
                .put("title", title)
                .put("assignedUserId", userId)
                .put("dueDate", "2026-12-18")
                .put("priority", "HIGH");
    }
}
