package com.growfin.taskapi.entity;

/** Must match the database constraint ck_tasks_status. */
public enum TaskStatus {
    TODO,
    IN_PROGRESS,
    DONE
}
