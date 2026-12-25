package com.growfin.task_management_api.service;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.entity.User;
import com.growfin.task_management_api.enums.EmailJobStatus;
import com.growfin.task_management_api.enums.TaskPriority;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.repository.EmailJobRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EmailWorkerTest {
    @Mock
    private EmailJobRepository jobs;
    @Mock
    private EmailClient emailClient;
    private EmailWorker worker;

    // A real circuit breaker: 5 failures in a row open it for 30 seconds.
    @BeforeEach
    void createWorker() {
        worker = new EmailWorker(jobs, emailClient, new CircuitBreaker(5, 30));
    }

    // The provider is down and 6 jobs are due. After 5 failures the circuit opens, so the 6th job
    // is not sent at all: it stays PENDING with no attempt used up, and it is not saved.
    @Test
    void anOpenCircuitStopsSendingTheRemainingJobs() {
        List<EmailJob> due = List.of(newJob(), newJob(), newJob(), newJob(), newJob(), newJob());
        when(jobs.findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(eq(EmailJobStatus.PENDING), any()))
                .thenReturn(due);
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(emailClient).send(any());

        worker.sendDueEmails();

        verify(emailClient, times(5)).send(any());
        verify(jobs, times(5)).save(any());
        EmailJob sixth = due.get(5);
        assertEquals(EmailJobStatus.PENDING, sixth.getStatus());
        assertEquals(0, sixth.getAttempts());
        verify(jobs, never()).save(sixth);

        // The next run, a second later, does not call the provider either.
        worker.sendDueEmails();
        verify(emailClient, times(5)).send(any());
    }

    // A job the provider accepts is marked DONE and saved.
    @Test
    void marksASentJobDone() {
        EmailJob job = newJob();
        when(jobs.findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(eq(EmailJobStatus.PENDING), any()))
                .thenReturn(List.of(job));

        worker.sendDueEmails();

        verify(emailClient).send(job);
        verify(jobs).save(job);
        assertEquals(EmailJobStatus.DONE, job.getStatus());
        assertEquals(0, job.getAttempts());
        assertNull(job.getLastError());
    }

    // A failed job stays PENDING, counts the attempt, and waits 2 seconds before the next try.
    @Test
    void aFailedJobWaitsBeforeTheNextTry() {
        EmailJob job = newJob();
        when(jobs.findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(eq(EmailJobStatus.PENDING), any()))
                .thenReturn(List.of(job));
        doThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR)).when(emailClient).send(job);

        // The worker rounds times to microseconds (what the database stores), so round here too.
        LocalDateTime before = now().truncatedTo(ChronoUnit.MICROS);
        worker.sendDueEmails();
        LocalDateTime after = now();

        verify(jobs).save(job);
        assertEquals(EmailJobStatus.PENDING, job.getStatus());
        assertEquals(1, job.getAttempts());
        assertEquals("500 INTERNAL_SERVER_ERROR", job.getLastError());
        assertFalse(job.getNextAttemptAt().isBefore(before.plusSeconds(2)));
        assertFalse(job.getNextAttemptAt().isAfter(after.plusSeconds(2)));
    }

    // Each failure doubles the wait (2, 4, 8, 16 seconds). The 5th failure makes the job DEAD.
    @Test
    void theFifthFailureMakesTheJobDead() {
        EmailJob job = newJob();
        LocalDateTime time = LocalDateTime.of(2027, 1, 1, 9, 0);

        long[] expectedWaits = {2, 4, 8, 16};
        for (int attempt = 1; attempt <= 4; attempt++) {
            job.recordFailure("Provider down", time);
            assertEquals(attempt, job.getAttempts());
            assertEquals(EmailJobStatus.PENDING, job.getStatus());
            assertEquals(time.plusSeconds(expectedWaits[attempt - 1]), job.getNextAttemptAt());
        }

        job.recordFailure("Provider down", time);
        assertEquals(5, job.getAttempts());
        assertEquals(EmailJobStatus.DEAD, job.getStatus());
    }

    // The worker logs the DEAD case differently. Here the job already has 4 failures behind it.
    @Test
    void workerMarksTheJobDeadOnItsFifthFailure() {
        EmailJob job = newJob();
        for (int attempt = 1; attempt <= 4; attempt++) {
            job.recordFailure("Provider down", now());
        }
        when(jobs.findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(eq(EmailJobStatus.PENDING), any()))
                .thenReturn(List.of(job));
        doThrow(new ResourceAccessException("Read timed out")).when(emailClient).send(job);

        worker.sendDueEmails();

        assertEquals(EmailJobStatus.DEAD, job.getStatus());
        assertEquals("Read timed out", job.getLastError());
        verify(jobs).save(job);
    }

    // Long error messages are cut to fit the 500-character column. A missing message stays empty.
    @Test
    void errorMessagesAreShortenedToFitTheColumn() {
        EmailJob job = newJob();

        job.recordFailure("x".repeat(600), now());
        assertEquals(500, job.getLastError().length());

        job.recordFailure(null, now());
        assertNull(job.getLastError());
    }

    // Retrying gives the job a fresh start: PENDING, no attempts, due now.
    @Test
    void retryPutsTheJobBackInTheQueue() {
        EmailJob job = newJob();
        LocalDateTime time = LocalDateTime.of(2027, 1, 1, 9, 0);
        for (int attempt = 1; attempt <= 5; attempt++) {
            job.recordFailure("Provider down", time);
        }

        job.retry(time.plusHours(1));

        assertEquals(EmailJobStatus.PENDING, job.getStatus());
        assertEquals(0, job.getAttempts());
        assertEquals(time.plusHours(1), job.getNextAttemptAt());
        assertEquals(time.plusHours(1), job.getUpdatedAt());
    }

    private static EmailJob newJob() {
        User assignee = new User();
        assignee.setId(1L);
        assignee.setName("Gideon");
        assignee.setEmail("gideon@gmail.com");
        Task task = new Task();
        task.setId(7L);
        task.updateDetails("Write report", null, LocalDate.of(2027, 1, 15), TaskStatus.PENDING,
                TaskPriority.HIGH, assignee);
        return EmailJob.forNewTask(task, now());
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC);
    }
}
