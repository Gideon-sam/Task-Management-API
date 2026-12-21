package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.request.EmailMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

// A fake email provider that can be broken on purpose. It "sends" an email by writing it to the log.
// It is open without a token, and nginx only forwards /api/, so it cannot be reached from the internet.
//   mock.failure-rate: share of calls that fail with 500 (0.3 = 30%, 1 = all, 0 = none)
//   mock.delay-ms:     how long to wait before answering (3000 = 3 seconds)
@RestController
public class MockEmailController {
    private static final Logger log = LoggerFactory.getLogger(MockEmailController.class);

    private final double failureRate;
    private final long delayMs;
    private final Random random = new Random();
    // Keys of emails already sent. A key seen again is ignored, so each email is sent at most once.
    private final Set<String> sentKeys = ConcurrentHashMap.newKeySet();

    public MockEmailController(@Value("${mock.failure-rate:0}") double failureRate,
                               @Value("${mock.delay-ms:0}") long delayMs) {
        this.failureRate = failureRate;
        this.delayMs = delayMs;
    }

    @PostMapping("/mock/email")
    public ResponseEntity<Map<String, String>> sendEmail(@RequestHeader("Idempotency-Key") String key,
                                                         @RequestBody EmailMessage email)
            throws InterruptedException {
        Thread.sleep(delayMs);

        if (random.nextDouble() < failureRate) {
            log.warn("MOCK EMAIL failed on purpose | Idempotency-Key {}", key);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(Map.of("error", "Mock failure"));
        }
        if (!sentKeys.add(key)) {
            log.info("MOCK EMAIL ignored, already sent | Idempotency-Key {}", key);
            return ResponseEntity.ok(Map.of("result", "already sent"));
        }
        log.info("MOCK EMAIL sent to {} | subject \"{}\" | Idempotency-Key {}", email.to(), email.subject(), key);
        return ResponseEntity.ok(Map.of("result", "sent"));
    }
}
