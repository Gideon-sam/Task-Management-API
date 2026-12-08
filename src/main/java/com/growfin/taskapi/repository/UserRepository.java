package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * Database access for users. Spring Data writes the SQL from the method name, e.g.
 * existsByEmail -> "select count(*) > 0 from users where email = ?".
 */
public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    /** All users, oldest first: "select * from users order by id". */
    List<User> findAllByOrderByIdAsc();
}
