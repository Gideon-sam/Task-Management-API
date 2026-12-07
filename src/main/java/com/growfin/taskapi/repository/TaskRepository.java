package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.Task;
import com.growfin.taskapi.entity.TaskPriority;
import com.growfin.taskapi.entity.TaskStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

/**
 * Database access for tasks.
 * <p>
 * <b>Why "JOIN FETCH t.user"?</b> A task's user is LAZY. If we loaded 20 tasks
 * and then read each task's user name, Hibernate would run 1 query for the
 * tasks + 20 more for the users = 21 queries (the "N+1 problem").
 * JOIN FETCH loads the users in the SAME query, so it is always 1 query.
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    /**
     * Search with optional filters. A filter that is null is skipped, because
     * "(:status IS NULL OR ...)" is true when no status was given.
     * The search text is never null (the service passes "" for "no search"),
     * and LIKE '%%' matches every title.
     * <p>
     * countQuery is the query Spring runs to get the total number of matches
     * for pagination ("page 1 of 5").
     */
    @Query(value = """
            SELECT t FROM Task t JOIN FETCH t.user
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.user.id = :userId)
              AND LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
            """,
            countQuery = """
            SELECT COUNT(t) FROM Task t
            WHERE (:status IS NULL OR t.status = :status)
              AND (:priority IS NULL OR t.priority = :priority)
              AND (:userId IS NULL OR t.user.id = :userId)
              AND LOWER(t.title) LIKE LOWER(CONCAT('%', :search, '%'))
            """)
    Page<Task> search(TaskStatus status, TaskPriority priority, Long userId, String search, Pageable pageable);

    /** Load one task together with its user in a single query. */
    @Query("SELECT t FROM Task t JOIN FETCH t.user WHERE t.id = :id")
    Optional<Task> findByIdWithUser(Long id);

    /** Used before deleting a user: does the user still own any task? */
    boolean existsByUserId(Long userId);
}
