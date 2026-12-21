package com.growfin.task_management_api.repository;

import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.enums.TaskPriority;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {
    // Every matching task, oldest first. Used by /api/tasks/status/{status} and /api/tasks/user/{userId}.
    @Query("""
            SELECT t FROM Task t JOIN FETCH t.assignedTo
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.assignedTo.id = :userId)
              AND (:title IS NULL OR LOCATE(CAST(:title AS String), LOWER(t.title)) > 0)
            ORDER BY t.id
            """)
    List<Task> search(@Param("status") TaskStatus status,
                      @Param("priority") TaskPriority priority,
                      @Param("userId") Long userId,
                      @Param("title") String title);

    // One page for GET /api/tasks, newest first (keyset pagination).
    // "after" is the last ID of the previous page; this page starts with the next smaller ID.
    // New tasks get bigger IDs, so they never push older tasks onto another page.
    @Query("""
            SELECT t FROM Task t JOIN FETCH t.assignedTo
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.assignedTo.id = :userId)
              AND (:title IS NULL OR LOCATE(CAST(:title AS String), LOWER(t.title)) > 0)
              AND (:after IS NULL OR t.id < :after)
            ORDER BY t.id DESC
            """)
    List<Task> searchPage(@Param("status") TaskStatus status,
                          @Param("priority") TaskPriority priority,
                          @Param("userId") Long userId,
                          @Param("title") String title,
                          @Param("after") Long after,
                          Limit limit);

    boolean existsByAssignedToId(Long userId);
}
