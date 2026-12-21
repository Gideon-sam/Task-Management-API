package com.growfin.task_management_api.entity;

import com.growfin.task_management_api.enums.EmailJobStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

// One row in the email_jobs table: an email that still has to be sent, or has been.
// The job keeps its own copy of the address and text, so it does not depend on the task later.
// task_id has no foreign key on purpose: deleting a task must not be blocked by its email job.
@Entity
@Table(name = "email_jobs", indexes = {
        // The worker looks for PENDING jobs whose next_attempt_at has passed.
        @Index(name = "idx_email_jobs_status_next_attempt", columnList = "status, next_attempt_at")
})
public class EmailJob {
    // After this many failed attempts the job is marked DEAD.
    public static final int MAX_ATTEMPTS = 5;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "recipient_email", nullable = false, length = 254)
    private String recipientEmail;

    @Column(nullable = false, length = 255)
    private String subject;

    @Column(nullable = false, length = 1000)
    private String message;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EmailJobStatus status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "next_attempt_at", nullable = false)
    private LocalDateTime nextAttemptAt;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    // Hibernate needs a no-argument constructor to load database rows.
    protected EmailJob() {
    }

    // A new job for the assignee of a task that was just created. It can be sent straight away.
    public static EmailJob forNewTask(Task task, LocalDateTime now) {
        EmailJob job = new EmailJob();
        User assignee = task.getAssignedTo();
        job.taskId = task.getId();
        job.recipientEmail = assignee.getEmail();
        job.subject = "New task: " + task.getTitle();
        job.message = "Hi " + assignee.getName() + ", you have a new task \"" + task.getTitle()
                + "\" due on " + task.getDueDate() + ".";
        job.status = EmailJobStatus.PENDING;
        job.attempts = 0;
        job.nextAttemptAt = now;
        job.createdAt = now;
        job.updatedAt = now;
        return job;
    }

    public void markDone(LocalDateTime now) {
        status = EmailJobStatus.DONE;
        lastError = null;
        updatedAt = now;
    }

    // Exponential backoff: wait 2, 4, 8, then 16 seconds. The 5th failure makes the job DEAD.
    public void recordFailure(String error, LocalDateTime now) {
        attempts = attempts + 1;
        lastError = shorten(error);
        updatedAt = now;
        if (attempts >= MAX_ATTEMPTS) {
            status = EmailJobStatus.DEAD;
        } else {
            nextAttemptAt = now.plusSeconds((long) Math.pow(2, attempts));
        }
    }

    // An admin puts a DEAD job back in the queue. It gets 5 new attempts, starting now.
    public void retry(LocalDateTime now) {
        status = EmailJobStatus.PENDING;
        attempts = 0;
        nextAttemptAt = now;
        updatedAt = now;
    }

    private static String shorten(String error) {
        if (error == null || error.length() <= 500) {
            return error;
        }
        return error.substring(0, 500);
    }

    public Long getId() {
        return id;
    }

    public Long getTaskId() {
        return taskId;
    }

    public String getRecipientEmail() {
        return recipientEmail;
    }

    public String getSubject() {
        return subject;
    }

    public String getMessage() {
        return message;
    }

    public EmailJobStatus getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public LocalDateTime getNextAttemptAt() {
        return nextAttemptAt;
    }

    public String getLastError() {
        return lastError;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
