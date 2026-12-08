package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.Task;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/**
 * Database access for tasks.
 * <p>
 * Why "JOIN FETCH t.user"? It loads each task together with its user in ONE
 * SQL query. Without it, Hibernate would run 1 query for the tasks plus 1 more
 * query per task for its user (the "N+1 problem").
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    /** Search tasks. A filter that is null is ignored ("(:status IS NULL OR ...)" is then true). */
    @Query("""
            SELECT t FROM Task t JOIN FETCH t.user
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.user.id = :userId)
              AND LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
            ORDER BY t.id
            """)
    List<Task> search(TaskStatus status, TaskPriority priority, Long userId, String search);

    /** Load one task together with its user in one query. */
    @Query("SELECT t FROM Task t JOIN FETCH t.user WHERE t.id = :id")
    Optional<Task> findByIdWithUser(Long id);

    /** Does this user still own any task? (checked before deleting a user) */
    boolean existsByUserId(Long userId);
}
