package com.growfin.task_management_api.repository;

import com.growfin.task_management_api.entity.EmailJob;
import com.growfin.task_management_api.enums.EmailJobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;

public interface EmailJobRepository extends JpaRepository<EmailJob, Long> {
    // The worker's query: at most 10 jobs with this status that are due, oldest first.
    List<EmailJob> findTop10ByStatusAndNextAttemptAtLessThanEqualOrderByIdAsc(EmailJobStatus status,
                                                                             LocalDateTime now);

    List<EmailJob> findByStatusOrderByIdAsc(EmailJobStatus status);

    List<EmailJob> findAllByOrderByIdAsc();
}
