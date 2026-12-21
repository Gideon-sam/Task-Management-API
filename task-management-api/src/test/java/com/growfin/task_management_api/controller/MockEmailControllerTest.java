package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.request.EmailMessage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.ResponseEntity;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

// The fake email provider, tested as a plain Java object.
@ExtendWith(OutputCaptureExtension.class)
class MockEmailControllerTest {
    private static final EmailMessage EMAIL = new EmailMessage("gideon@gmail.com", "New task: Write report", "Hi");

    // failure-rate 0: every call works. The email is logged once; the same key again is ignored.
    @Test
    void sendsEachKeyOnlyOnce(CapturedOutput output) throws InterruptedException {
        MockEmailController provider = new MockEmailController(0, 0);

        ResponseEntity<Map<String, String>> first = provider.sendEmail("17", EMAIL);
        ResponseEntity<Map<String, String>> again = provider.sendEmail("17", EMAIL);

        assertEquals(200, first.getStatusCode().value());
        assertEquals(Map.of("result", "sent"), first.getBody());
        assertEquals(200, again.getStatusCode().value());
        assertEquals(Map.of("result", "already sent"), again.getBody());
        assertThat(output.getAll())
                .containsOnlyOnce("MOCK EMAIL sent to gideon@gmail.com")
                .contains("MOCK EMAIL ignored, already sent | Idempotency-Key 17");
    }

    // failure-rate 1: every call fails with 500 and nothing is sent. It also waits mock.delay-ms first.
    @Test
    void failsEveryCallWhenTheFailureRateIsOne(CapturedOutput output) throws InterruptedException {
        MockEmailController provider = new MockEmailController(1, 1);

        ResponseEntity<Map<String, String>> answer = provider.sendEmail("17", EMAIL);

        assertEquals(500, answer.getStatusCode().value());
        assertThat(output.getAll()).contains("MOCK EMAIL failed on purpose | Idempotency-Key 17")
                .doesNotContain("MOCK EMAIL sent");
    }
}
