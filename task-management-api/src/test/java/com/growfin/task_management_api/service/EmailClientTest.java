package com.growfin.task_management_api.service;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.HttpServerErrorException;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

// Sends real HTTP requests to a tiny web server that Java itself provides, started just for this test.
class EmailClientTest {
    private HttpServer provider;
    private int answerStatus;
    private String receivedKey;
    private String receivedBody;

    @BeforeEach
    void startProvider() throws IOException {
        provider = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        provider.createContext("/mock/email", exchange -> {
            receivedKey = exchange.getRequestHeaders().getFirst("Idempotency-Key");
            receivedBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(answerStatus, -1);
            exchange.close();
        });
        provider.start();
    }

    @AfterEach
    void stopProvider() {
        provider.stop(0);
    }

    // The job ID goes in the Idempotency-Key header, and the email in the JSON body.
    @Test
    void sendsTheJobWithItsIdAsTheIdempotencyKey() {
        answerStatus = 200;

        client().send(job(42L));

        assertEquals("42", receivedKey);
        assertTrue(receivedBody.contains("\"to\":\"gideon@gmail.com\""));
        assertTrue(receivedBody.contains("\"subject\":\"New task: Write report\""));
    }

    // An error answer becomes an exception, which the worker counts as a failed attempt.
    @Test
    void anErrorFromTheProviderIsThrown() {
        answerStatus = 500;
        EmailClient client = client();
        EmailJob job = job(42L);

        assertThrows(HttpServerErrorException.class, () -> client.send(job));
    }

    private EmailClient client() {
        return new EmailClient("http://localhost:" + provider.getAddress().getPort() + "/mock/email");
    }

    private static EmailJob job(long id) {
        User assignee = new User();
        assignee.setName("Gideon");
        assignee.setEmail("gideon@gmail.com");
        Task task = new Task();
        task.setId(7L);
        task.updateDetails("Write report", null, LocalDate.of(2027, 1, 15), TaskStatus.PENDING,
                TaskPriority.HIGH, assignee);
        EmailJob job = EmailJob.forNewTask(task, LocalDateTime.of(2027, 1, 1, 9, 0));
        // A saved job gets its ID from the database. Here we set it by hand.
        ReflectionTestUtils.setField(job, "id", id);
        return job;
    }
}
