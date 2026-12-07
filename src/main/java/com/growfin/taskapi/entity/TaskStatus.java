package com.growfin.taskapi.entity;

/** Lifecycle of a task. Must match the CHECK constraint ck_tasks_status. */
public enum TaskStatus {
    TODO,
    IN_PROGRESS,
    DONE
}
