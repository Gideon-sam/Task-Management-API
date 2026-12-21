package com.growfin.task_management_api.controller;

import com.growfin.task_management_api.dto.response.EmailJobResponse;
import com.growfin.task_management_api.enums.EmailJobStatus;
import com.growfin.task_management_api.service.EmailJobService;
import jakarta.validation.constraints.Positive;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

// Like every /api endpoint, these need a valid token.
@RestController
@RequestMapping("/api/admin/jobs")
public class AdminJobController {
    private final EmailJobService emailJobService;

    public AdminJobController(EmailJobService emailJobService) {
        this.emailJobService = emailJobService;
    }

    // GET /api/admin/jobs?status=DEAD lists the dead letter queue. Without "status" it lists every job.
    @GetMapping
    public List<EmailJobResponse> getJobs(@RequestParam(required = false) EmailJobStatus status) {
        return emailJobService.getJobs(status);
    }

    @PostMapping("/{id}/retry")
    public EmailJobResponse retryJob(@PathVariable @Positive Long id) {
        return emailJobService.retryJob(id);
    }
}
