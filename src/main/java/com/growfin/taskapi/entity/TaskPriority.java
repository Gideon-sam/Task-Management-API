package com.growfin.taskapi.entity;

/** How urgent a task is. Must match the CHECK constraint ck_tasks_priority. */
public enum TaskPriority {
    LOW,
    MEDIUM,
    HIGH
}
