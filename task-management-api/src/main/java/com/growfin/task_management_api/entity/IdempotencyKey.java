package com.growfin.task_management_api.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

import java.time.Duration;
import java.time.LocalDateTime;

// One row in the idempotency_keys table: a key a client sent with POST /api/tasks and the task it created.
// The key is the primary key, so the database itself refuses a second row with the same key.
@Entity
@Table(name = "idempotency_keys", indexes = {
        // Used to delete keys older than 24 hours.
        @Index(name = "idx_idempotency_keys_created_at", columnList = "created_at")
})
public class IdempotencyKey implements Persistable<String> {
    // A key can be reused for this long. After that it counts as a new key.
    public static final Duration LIFETIME = Duration.ofHours(24);

    @Id
    @Column(name = "idempotency_key", length = 36)
    private String key;

    // A fingerprint of the request body, to notice the same key being sent with a different body.
    @Column(name = "request_hash", nullable = false, length = 36)
    private String requestHash;

    @Column(name = "task_id", nullable = false)
    private Long taskId;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    // We choose the id ourselves, so Spring Data cannot tell a new key from a saved one. Without this,
    // save() first looks the row up, and if another request saved the same key a moment ago it would
    // overwrite that row instead of failing. With it, saving a new key is always a plain INSERT, and
    // the database refuses the second one. Keys read from the database are not new.
    @Transient
    private boolean isNew = true;

    // Hibernate needs a no-argument constructor to load database rows.
    protected IdempotencyKey() {
    }

    public IdempotencyKey(String key, String requestHash, Long taskId, LocalDateTime createdAt) {
        this.key = key;
        this.requestHash = requestHash;
        this.taskId = taskId;
        this.createdAt = createdAt;
    }

    public boolean isExpired(LocalDateTime now) {
        return createdAt.isBefore(now.minus(LIFETIME));
    }

    // An expired key was sent again: it now belongs to the new request and its task.
    public void reuse(String requestHash, Long taskId, LocalDateTime now) {
        this.requestHash = requestHash;
        this.taskId = taskId;
        this.createdAt = now;
    }

    @PostLoad
    @PostPersist
    void markSaved() {
        this.isNew = false;
    }

    @Override
    public boolean isNew() {
        return isNew;
    }

    @Override
    public String getId() {
        return key;
    }

    public String getKey() {
        return key;
    }

    public String getRequestHash() {
        return requestHash;
    }

    public Long getTaskId() {
        return taskId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
