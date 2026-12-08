package com.growfin.taskapi.repository;

import com.growfin.taskapi.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    List<User> findAllByOrderByIdAsc();
}
