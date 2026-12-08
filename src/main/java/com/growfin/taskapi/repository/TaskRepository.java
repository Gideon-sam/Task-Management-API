package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.Task;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Task queries. {@code JOIN FETCH t.user} loads each task together with its user
 * in a single query, which avoids the N+1 query problem.
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    /** Every filter is optional: a null value matches all tasks. */
    @Query("""
            SELECT t FROM Task t JOIN FETCH t.user
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.user.id = :userId)
              AND LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
            ORDER BY t.id
            """)
    List<Task> search(TaskStatus status, TaskPriority priority, Long userId, String search);

    @Query("SELECT t FROM Task t JOIN FETCH t.user WHERE t.id = :id")
    Optional<Task> findByIdWithUser(Long id);

    boolean existsByUserId(Long userId);
}
