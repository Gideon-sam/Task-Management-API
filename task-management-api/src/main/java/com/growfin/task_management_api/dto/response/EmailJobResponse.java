package com.growfin.task_management_api.dto.response;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.enums.EmailJobStatus;

import java.time.LocalDateTime;

// How an email job is shown by GET /api/admin/jobs.
public record EmailJobResponse(
        Long id,
        Long taskId,
        String recipientEmail,
        String subject,
        EmailJobStatus status,
        int attempts,
        LocalDateTime nextAttemptAt,
        String lastError,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {
    public static EmailJobResponse from(EmailJob job) {
        return new EmailJobResponse(job.getId(), job.getTaskId(), job.getRecipientEmail(), job.getSubject(),
                job.getStatus(), job.getAttempts(), job.getNextAttemptAt(), job.getLastError(),
                job.getCreatedAt(), job.getUpdatedAt());
    }
}
