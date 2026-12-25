package com.growfin.task_management_api.service;

import com.growfin.task_management_api.service.CircuitBreaker.State;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The circuit breaker on its own: 5 failures in a row open it for 30 seconds.
class CircuitBreakerTest {
    private static final LocalDateTime T = LocalDateTime.of(2027, 1, 1, 9, 0);

    private final CircuitBreaker breaker = new CircuitBreaker(5, 30);

    @Test
    void startsClosedAndAllowsCalls() {
        assertEquals(State.CLOSED, breaker.state(T));
        assertTrue(breaker.allowsCall(T));
    }

    @Test
    void theFifthFailureInARowOpensIt() {
        for (int failure = 1; failure <= 4; failure++) {
            assertFalse(breaker.recordFailure(T));
            assertEquals(State.CLOSED, breaker.state(T));
        }

        assertTrue(breaker.recordFailure(T));
        assertEquals(State.OPEN, breaker.state(T));
        assertFalse(breaker.allowsCall(T));
    }

    // "In a row": one success in between starts the count again.
    @Test
    void aSuccessStartsTheCountAgain() {
        failTimes(4, T);
        breaker.recordSuccess();
        failTimes(4, T);

        assertEquals(State.CLOSED, breaker.state(T));
    }

    @Test
    void after30SecondsOneTrialCallIsAllowed() {
        failTimes(5, T);

        assertEquals(State.OPEN, breaker.state(T.plusSeconds(29)));
        assertEquals(State.HALF_OPEN, breaker.state(T.plusSeconds(30)));
        assertTrue(breaker.allowsCall(T.plusSeconds(30)));
    }

    @Test
    void aSuccessfulTrialCallClosesIt() {
        failTimes(5, T);

        breaker.recordSuccess();

        assertEquals(State.CLOSED, breaker.state(T.plusSeconds(30)));
    }

    // A failed trial call opens it again straight away, for another 30 seconds.
    @Test
    void aFailedTrialCallOpensItAgain() {
        failTimes(5, T);
        LocalDateTime trial = T.plusSeconds(30);

        assertTrue(breaker.recordFailure(trial));

        assertEquals(State.OPEN, breaker.state(trial.plusSeconds(29)));
        assertEquals(State.HALF_OPEN, breaker.state(trial.plusSeconds(30)));
    }

    private void failTimes(int times, LocalDateTime when) {
        for (int i = 0; i < times; i++) {
            breaker.recordFailure(when);
        }
    }
}
