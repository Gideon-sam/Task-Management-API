package com.growfin.task_management_api.integration;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.growfin.task_management_api.entity.IdempotencyKey;
import com.growfin.task_management_api.service.IdempotencyService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// POST /api/tasks with an Idempotency-Key header, against the real database.
class IdempotencyIT extends ApiTestSupport {
    private static final String TASKS = "/api/tasks";

    @Autowired
    IdempotencyService idempotencyService;

    // The brief's test: send the same POST three times. Only one task (and one email job) appears.
    @Test
    void sendingTheSameRequestThreeTimesCreatesOneTask() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String key = UUID.randomUUID().toString();
        ObjectNode body = taskBody(userId, "Write report");

        long first = taskIdFrom(postWithKey(key, body).andExpect(status().isCreated()));
        long second = taskIdFrom(postWithKey(key, body).andExpect(status().isCreated()));
        long third = taskIdFrom(postWithKey(key, body).andExpect(status().isCreated()));

        assertEquals(first, second);
        assertEquals(first, third);
        assertEquals(1, tasks.count());
        assertEquals(1, emailJobs.count());
    }

    // The brief's test: the same POST twice at the same moment. Still only one task.
    @Test
    void twoRequestsWithTheSameKeyAtTheSameMomentCreateOneTask() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String key = UUID.randomUUID().toString();
        String body = taskBody(userId, "Write report").toString();

        // Both threads wait at the starting line, then send together.
        int requests = 2;
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService threads = Executors.newFixedThreadPool(requests);
        List<Future<MockHttpServletResponse>> answers = new ArrayList<>();
        Callable<MockHttpServletResponse> send = () -> {
            start.await();
            return mvc.perform(post(TASKS).header("Idempotency-Key", key)
                    .contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
        };
        for (int i = 0; i < requests; i++) {
            answers.add(threads.submit(send));
        }
        start.countDown();

        List<Long> taskIds = new ArrayList<>();
        for (Future<MockHttpServletResponse> answer : answers) {
            MockHttpServletResponse response = answer.get();
            assertEquals(201, response.getStatus());
            taskIds.add(json.readTree(response.getContentAsString()).get("id").asLong());
        }
        threads.shutdown();

        assertEquals(taskIds.get(0), taskIds.get(1));
        assertEquals(1, tasks.count());
        assertEquals(1, emailJobs.count());
    }

    // The same key with a different body is refused with 422, and nothing new is saved.
    @Test
    void theSameKeyWithADifferentBodyReturns422() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String key = UUID.randomUUID().toString();
        postWithKey(key, taskBody(userId, "Write report")).andExpect(status().isCreated());

        postWithKey(key, taskBody(userId, "Something else"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.status").value(422))
                .andExpect(jsonPath("$.message")
                        .value("This Idempotency-Key was already used with a different request body"));

        assertEquals(1, tasks.count());
    }

    // Different keys are different requests, so each one creates its own task.
    @Test
    void differentKeysCreateDifferentTasks() throws Exception {
        long userId = createUser("gideon@gmail.com");
        ObjectNode body = taskBody(userId, "Write report");

        long first = taskIdFrom(postWithKey(UUID.randomUUID().toString(), body));
        long second = taskIdFrom(postWithKey(UUID.randomUUID().toString(), body));

        assertNotEquals(first, second);
        assertEquals(2, tasks.count());
    }

    @Test
    void aKeyThatIsNotAUuidReturns400() throws Exception {
        long userId = createUser("gideon@gmail.com");

        postWithKey("not-a-uuid", taskBody(userId, "Write report"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'Idempotency-Key'"));
        assertEquals(0, tasks.count());
    }

    // A key older than 24 hours has expired, so sending it again creates a new task.
    @Test
    void aKeyOlderThan24HoursCreatesANewTask() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String key = UUID.randomUUID().toString();
        ObjectNode body = taskBody(userId, "Write report");
        long oldTask = taskIdFrom(postWithKey(key, body));
        makeKeyOld(key, oldTask);

        long newTask = taskIdFrom(postWithKey(key, body).andExpect(status().isCreated()));

        assertNotEquals(oldTask, newTask);
        assertEquals(newTask, idempotencyKeys.findById(key).orElseThrow().getTaskId());
    }

    // The hourly cleanup deletes expired keys and keeps the others.
    @Test
    void cleanupDeletesOnlyExpiredKeys() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String oldKey = UUID.randomUUID().toString();
        String newKey = UUID.randomUUID().toString();
        makeKeyOld(oldKey, taskIdFrom(postWithKey(oldKey, taskBody(userId, "Old"))));
        postWithKey(newKey, taskBody(userId, "New"));

        idempotencyService.deleteExpiredKeys();

        assertFalse(idempotencyKeys.existsById(oldKey));
        assertTrue(idempotencyKeys.existsById(newKey));
    }

    // Moves a saved key 25 hours into the past.
    private void makeKeyOld(String key, long taskId) {
        IdempotencyKey saved = idempotencyKeys.findById(key).orElseThrow();
        LocalDateTime longAgo = LocalDateTime.now(ZoneOffset.UTC).minusHours(25);
        saved.reuse(saved.getRequestHash(), taskId, longAgo);
        idempotencyKeys.save(saved);
    }

    // A new key object for a key that is already saved is refused, never written over the saved row.
    // This is what keeps two requests sent at the same moment from both creating a task.
    @Test
    void savingAKeyThatAlreadyExistsIsRefused() throws Exception {
        long userId = createUser("gideon@gmail.com");
        String key = UUID.randomUUID().toString();
        long taskId = taskIdFrom(postWithKey(key, taskBody(userId, "Write report")));

        IdempotencyKey sameKeyAgain = new IdempotencyKey(key, "other-hash", taskId + 1, LocalDateTime.now());
        assertThrows(DataIntegrityViolationException.class, () -> idempotencyKeys.saveAndFlush(sameKeyAgain));

        IdempotencyKey stillSaved = idempotencyKeys.findById(key).orElseThrow();
        assertEquals(key, stillSaved.getId());
        assertEquals(taskId, stillSaved.getTaskId());
        assertFalse(stillSaved.isNew());
    }

    private ResultActions postWithKey(String key, ObjectNode body) throws Exception {
        return mvc.perform(post(TASKS).header("Idempotency-Key", key)
                .contentType(MediaType.APPLICATION_JSON).content(body.toString()));
    }

    private long taskIdFrom(ResultActions result) throws Exception {
        return json.readTree(result.andReturn().getResponse().getContentAsString()).get("id").asLong();
    }
}
