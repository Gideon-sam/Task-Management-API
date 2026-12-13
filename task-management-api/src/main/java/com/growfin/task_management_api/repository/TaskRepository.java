package com.growfin.task_management_api.repository;

import com.growfin.task_management_api.entity.Task;
import com.growfin.task_management_api.enums.TaskStatus;
import com.growfin.task_management_api.enums.TaskPriority;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TaskRepository extends JpaRepository<Task, Long> {
    // The title cast gives PostgreSQL a text type even when the filter is null.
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

    boolean existsByAssignedToId(Long userId);
}
