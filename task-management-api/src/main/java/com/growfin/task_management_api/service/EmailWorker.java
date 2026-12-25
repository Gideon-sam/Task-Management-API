package com.growfin.task_management_api.service;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.enums.EmailJobStatus;
import com.growfin.task_management_api.repository.EmailJobRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;

// Sends the queued emails in the background, so a slow or broken provider never slows down the API.
@Component
public class EmailWorker {
    private static final Logger log = LoggerFactory.getLogger(EmailWorker.class);

    private final EmailJobRepository emailJobRepository;
    private final EmailClient emailClient;
    private final CircuitBreaker circuitBreaker;

    public EmailWorker(EmailJobRepository emailJobRepository, EmailClient emailClient,
                       CircuitBreaker circuitBreaker) {
        this.emailJobRepository = emailJobRepository;
        this.emailClient = emailClient;
        this.circuitBreaker = circuitBreaker;
    }

    // Runs 1 second after the previous run finished. Takes at most 10 due jobs each time (backpressure),
    // so a long queue is worked through steadily instead of all at once.
    // No database transaction is open while the provider is called; each job is saved on its own.
    @Scheduled(fixedDelay = 1000, initialDelayString = "${email.worker.initial-delay-ms:1000}")
    public void sendDueEmails() {
        List<EmailJob> jobs = emailJobRepository
                .findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(EmailJobStatus.PENDING, now());
        for (EmailJob job : jobs) {
            if (!circuitBreaker.allowsCall(now())) {
                // The provider looks down. Leave the remaining jobs untouched (still PENDING, no attempt
                // used up) and try again in a later run.
                return;
            }
            send(job);
        }
    }

    private void send(EmailJob job) {
        try {
            emailClient.send(job);
            circuitBreaker.recordSuccess();
            job.markDone(now());
            log.info("Email job {} sent to {}", job.getId(), job.getRecipientEmail());
        } catch (RestClientException failure) {
            job.recordFailure(failure.getMessage(), now());
            if (job.getStatus() == EmailJobStatus.DEAD) {
                log.error("Email job {} failed {} times and is now DEAD: {}",
                        job.getId(), job.getAttempts(), failure.getMessage());
            } else {
                log.warn("Email job {} failed (attempt {}), next try at {}: {}",
                        job.getId(), job.getAttempts(), job.getNextAttemptAt(), failure.getMessage());
            }
            if (circuitBreaker.recordFailure(now())) {
                log.error("Email provider keeps failing. Circuit OPEN: no sends for a while, jobs stay PENDING");
            }
        }
        emailJobRepository.save(job);
    }

    private static LocalDateTime now() {
        return LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MICROS);
    }
}
