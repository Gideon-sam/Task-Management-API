package com.growfin.task_management_api.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;

// Stops calling the email provider for a while after it fails several times in a row, so a provider
// that is down is not hit 10 times a second and the queued jobs do not use up their 5 attempts.
//
//   CLOSED    : normal, calls go through. After 5 failures in a row -> OPEN.
//   OPEN      : no calls at all for 30 seconds. The jobs simply wait, still PENDING.
//   HALF_OPEN : the 30 seconds are over, one trial call is let through.
//               It works -> CLOSED again. It fails -> OPEN for another 30 seconds.
@Component
public class CircuitBreaker {
    public enum State { CLOSED, OPEN, HALF_OPEN }

    private final int failureThreshold;
    private final Duration openFor;

    private int failuresInARow = 0;
    private LocalDateTime openedAt;   // null while CLOSED

    public CircuitBreaker(@Value("${email.circuit.failures:5}") int failureThreshold,
                          @Value("${email.circuit.open-seconds:30}") long openSeconds) {
        this.failureThreshold = failureThreshold;
        this.openFor = Duration.ofSeconds(openSeconds);
    }

    public State state(LocalDateTime now) {
        if (openedAt == null) {
            return State.CLOSED;
        }
        return now.isBefore(openedAt.plus(openFor)) ? State.OPEN : State.HALF_OPEN;
    }

    // May the provider be called now? Only OPEN says no.
    public boolean allowsCall(LocalDateTime now) {
        return state(now) != State.OPEN;
    }

    public void recordSuccess() {
        failuresInARow = 0;
        openedAt = null;
    }

    // Returns true when this failure opens the circuit.
    public boolean recordFailure(LocalDateTime now) {
        failuresInARow++;
        boolean trialCallFailed = openedAt != null;   // we were HALF_OPEN and the one trial call failed
        if (trialCallFailed || failuresInARow >= failureThreshold) {
            openedAt = now;
            return true;
        }
        return false;
    }
}
