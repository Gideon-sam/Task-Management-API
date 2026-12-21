package com.growfin.task_management_api;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

// @EnableScheduling runs the @Scheduled methods: the email worker and the idempotency key cleanup.
@SpringBootApplication
@EnableScheduling
public class TaskManagementApiApplication {
    public static void main(String[] args) {
        SpringApplication.run(TaskManagementApiApplication.class, args);
    }
}

