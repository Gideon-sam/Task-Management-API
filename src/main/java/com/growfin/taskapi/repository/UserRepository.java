package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Database access for users. Spring Data generates the SQL from the method
 * names, e.g. existsByEmail -> "select count(*) > 0 from users where email = ?".
 */
public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    /** Used on update: is this email taken by a DIFFERENT user? */
    boolean existsByEmailAndIdNot(String email, Long id);
}
