package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.response.EmailJobResponse;
import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.enums.EmailJobStatus;
import com.growfin.task_management_api.exception.ConflictException;
import com.growfin.task_management_api.exception.ResourceNotFoundException;
import com.growfin.task_management_api.repository.EmailJobRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

// The admin endpoints: look at the email jobs and put a DEAD one back in the queue.
@Service
@Transactional
public class EmailJobService {
    private final EmailJobRepository emailJobRepository;

    public EmailJobService(EmailJobRepository emailJobRepository) {
        this.emailJobRepository = emailJobRepository;
    }

    // All jobs, or only those with the given status, oldest first.
    public List<EmailJobResponse> getJobs(EmailJobStatus status) {
        List<EmailJob> jobs = status == null
                ? emailJobRepository.findAllByOrderByIdAsc()
                : emailJobRepository.findByStatusOrderByIdAsc(status);
        return jobs.stream().map(EmailJobResponse::from).toList();
    }

    // Only a DEAD job can be retried. A PENDING job is already queued and a DONE job was already sent.
    public EmailJobResponse retryJob(Long id) {
        EmailJob job = emailJobRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Email job not found with ID: " + id));
        if (job.getStatus() != EmailJobStatus.DEAD) {
            throw new ConflictException("Only DEAD jobs can be retried. This job is " + job.getStatus());
        }
        job.retry(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS));
        return EmailJobResponse.from(emailJobRepository.save(job));
    }
}
