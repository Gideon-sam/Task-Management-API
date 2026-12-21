package com.growfin.task_management_api.service;

import com.growfin.task_management_api.dto.request.EmailMessage;
import com.growfin.task_management_api.entity.EmailJob;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;

// Sends one email job to the email provider over HTTP.
@Component
public class EmailClient {
    private final RestClient restClient;

    public EmailClient(@Value("${email.provider-url}") String providerUrl) {
        // Give up on a provider that does not answer, so one stuck call cannot stop the worker for long.
        SimpleClientHttpRequestFactory timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(5));
        timeouts.setReadTimeout(Duration.ofSeconds(10));
        this.restClient = RestClient.builder().requestFactory(timeouts).baseUrl(providerUrl).build();
    }

    // Throws a RestClientException if the provider answers with an error or cannot be reached.
    // The job ID is the Idempotency-Key, so the provider sends a job's email at most once, even if
    // the app crashes after sending and before marking the job DONE, and then sends it again.
    public void send(EmailJob job) {
        restClient.post()
                .header("Idempotency-Key", job.getId().toString())
                .contentType(MediaType.APPLICATION_JSON)
                .body(new EmailMessage(job.getRecipientEmail(), job.getSubject(), job.getMessage()))
                .retrieve()
                .toBodilessEntity();
    }
}
