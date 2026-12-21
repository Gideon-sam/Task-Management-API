package com.growfin.task_management_api.integration;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.enums.EmailJobStatus;
import com.growfin.task_management_api.service.EmailClient;
import com.growfin.task_management_api.service.EmailWorker;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.client.HttpServerErrorException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// The email job queue, against the real database. The provider is replaced by a fake EmailClient,
// so each test decides whether sending works. The test calls the worker itself instead of waiting.
class EmailJobIT extends ApiTestSupport {
    private static final String JOBS = "/api/admin/jobs";

    @MockitoBean
    EmailClient emailClient;

    @Autowired
    EmailWorker worker;

    @Autowired
    JdbcTemplate jdbc;

    // Creating a task saves one PENDING email job for the assignee. Nothing is sent during the request.
    @Test
    void creatingATaskQueuesOneEmailJob() throws Exception {
        long taskId = createTask(createUser("gideon@gmail.com"), "Write report");

        mvc.perform(get(JOBS).param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].taskId").value(taskId))
                .andExpect(jsonPath("$[0].recipientEmail").value("gideon@gmail.com"))
                .andExpect(jsonPath("$[0].status").value("PENDING"))
                .andExpect(jsonPath("$[0].attempts").value(0));
        verify(emailClient, times(0)).send(any());
    }

    @Test
    void theWorkerSendsAJobAndMarksItDone() throws Exception {
        createTask(createUser("gideon@gmail.com"), "Write report");

        worker.sendDueEmails();

        EmailJob job = emailJobs.findAll().get(0);
        assertEquals(EmailJobStatus.DONE, job.getStatus());
        verify(emailClient).send(any());
    }

    // The brief's test: the provider always fails, so the job backs off until it is DEAD.
    // Then the provider works again, an admin retries the job, and exactly one email is sent.
    @Test
    void aJobThatKeepsFailingBecomesDeadAndCanBeRetried() throws Exception {
        createTask(createUser("gideon@gmail.com"), "Write report");
        long jobId = emailJobs.findAll().get(0).getId();
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(emailClient).send(any());

        // A failed job waits before its next try, so the worker skips it until then.
        worker.sendDueEmails();
        assertEquals(1, emailJobs.findById(jobId).orElseThrow().getAttempts());
        worker.sendDueEmails();
        assertEquals(1, emailJobs.findById(jobId).orElseThrow().getAttempts());

        // Instead of waiting 2 + 4 + 8 + 16 seconds, make the job due again before each run.
        for (int attempt = 2; attempt <= 5; attempt++) {
            makeJobsDueNow();
            worker.sendDueEmails();
        }
        EmailJob dead = emailJobs.findById(jobId).orElseThrow();
        assertEquals(EmailJobStatus.DEAD, dead.getStatus());
        assertEquals(5, dead.getAttempts());

        // The dead letter queue lists it.
        mvc.perform(get(JOBS).param("status", "DEAD"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(jobId))
                .andExpect(jsonPath("$[0].lastError").value("500 INTERNAL_SERVER_ERROR"));

        // The provider works again. Retrying puts the job back in the queue, and it is sent once.
        doNothing().when(emailClient).send(any());
        mvc.perform(post(JOBS + "/{id}/retry", jobId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.attempts").value(0));
        worker.sendDueEmails();
        worker.sendDueEmails();

        assertEquals(EmailJobStatus.DONE, emailJobs.findById(jobId).orElseThrow().getStatus());
        verify(emailClient, times(6)).send(any());   // 5 failed tries + 1 successful one
    }

    // Backpressure: one run takes at most 10 jobs. The rest wait for the next run.
    @Test
    void oneRunSendsAtMostTenJobs() throws Exception {
        long userId = createUser("gideon@gmail.com");
        for (int i = 1; i <= 12; i++) {
            createTask(userId, "Task " + i);
        }

        worker.sendDueEmails();
        assertEquals(10, emailJobs.findByStatusOrderByIdAsc(EmailJobStatus.DONE).size());
        assertEquals(2, emailJobs.findByStatusOrderByIdAsc(EmailJobStatus.PENDING).size());

        worker.sendDueEmails();
        assertEquals(12, emailJobs.findByStatusOrderByIdAsc(EmailJobStatus.DONE).size());
    }

    @Test
    void listsEveryJobWhenNoStatusIsGiven() throws Exception {
        long userId = createUser("gideon@gmail.com");
        createTask(userId, "First");
        createTask(userId, "Second");
        worker.sendDueEmails();
        createTask(userId, "Third");

        mvc.perform(get(JOBS))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(3))
                .andExpect(jsonPath("$[0].status").value("DONE"))
                .andExpect(jsonPath("$[2].status").value("PENDING"));
    }

    // Only a DEAD job can be retried: a PENDING job is already queued and a DONE job was already sent.
    @Test
    void onlyADeadJobCanBeRetried() throws Exception {
        createTask(createUser("gideon@gmail.com"), "Write report");
        long jobId = emailJobs.findAll().get(0).getId();

        mvc.perform(post(JOBS + "/{id}/retry", jobId))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Only DEAD jobs can be retried. This job is PENDING"));
    }

    @Test
    void retryingAnUnknownJobReturns404() throws Exception {
        createUser("gideon@gmail.com");

        mvc.perform(post(JOBS + "/{id}/retry", 999_999))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Email job not found with ID: 999999"));
    }

    @Test
    void anUnknownStatusOrJobIdReturns400() throws Exception {
        mvc.perform(get(JOBS).param("status", "LOST")).andExpect(status().isBadRequest());
        mvc.perform(post(JOBS + "/{id}/retry", 0)).andExpect(status().isBadRequest());
    }

    // Admin endpoints are /api endpoints, so they need a token too.
    @Test
    void adminEndpointsNeedAToken() throws Exception {
        mvc.perform(get(JOBS).with(withoutToken())).andExpect(status().isUnauthorized());
        mvc.perform(post(JOBS + "/1/retry").with(withoutToken())).andExpect(status().isUnauthorized());
    }

    // The fake provider is open without a token (only this server can reach it through nginx's setup).
    @Test
    void theFakeProviderIsOpenWithoutAToken() throws Exception {
        String email = """
                {"to":"gideon@gmail.com","subject":"New task: Write report","text":"Hi"}
                """;
        mvc.perform(post("/mock/email").with(withoutToken()).header("Idempotency-Key", "it-test-1")
                        .contentType(MediaType.APPLICATION_JSON).content(email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("sent"));
        mvc.perform(post("/mock/email").with(withoutToken()).header("Idempotency-Key", "it-test-1")
                        .contentType(MediaType.APPLICATION_JSON).content(email))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("already sent"));
    }

    // A time long ago is due in every time zone.
    private void makeJobsDueNow() {
        jdbc.update("UPDATE email_jobs SET next_attempt_at = ?", LocalDateTime.of(2000, 1, 1, 0, 0));
    }
}
