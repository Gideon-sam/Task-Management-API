package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateUserRequest;
import com.growfin.taskapi.dto.request.UpdateUserRequest;
import com.growfin.taskapi.dto.response.UserResponse;
import com.growfin.taskapi.entity.User;
import com.growfin.taskapi.exception.DuplicateResourceException;
import com.growfin.taskapi.exception.ResourceInUseException;
import com.growfin.taskapi.exception.ResourceNotFoundException;
import com.growfin.taskapi.exception.VersionConflictException;
import com.growfin.taskapi.mapper.UserMapper;
import com.growfin.taskapi.repository.TaskRepository;
import com.growfin.taskapi.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;

    public UserService(UserRepository userRepository, TaskRepository taskRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
    }

    /** Creates a user. Emails are stored in lower case and must be unique. */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        try {
            User user = new User(request.name().trim(), email);
            User saved = userRepository.save(user);
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Another request created the same email between the check above and this insert.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    public UserResponse getUser(Long id) {
        User user = findUser(id);
        return UserMapper.toResponse(user);
    }

    public List<UserResponse> listUsers() {
        List<User> users = userRepository.findAllByOrderByIdAsc();

        List<UserResponse> result = new ArrayList<>();
        for (User user : users) {
            result.add(UserMapper.toResponse(user));
        }
        return result;
    }

    /** Replaces name and email. Rejects the update if the client's version is out of date. */
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUser(id);

        if (!user.getVersion().equals(request.version())) {
            throw new VersionConflictException("User", id, request.version(), user.getVersion());
        }

        String email = request.email().trim().toLowerCase();
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        user.setName(request.name().trim());
        user.setEmail(email);

        User saved = userRepository.saveAndFlush(user);
        return UserMapper.toResponse(saved);
    }

    /** Deletes a user. Not allowed while the user still has tasks. */
    @Transactional
    public void deleteUser(Long id) {
        User user = findUser(id);

        if (taskRepository.existsByUserId(id)) {
            throw new ResourceInUseException("User with id " + id + " still has tasks. Delete or reassign them first.");
        }

        userRepository.delete(user);
    }

    private User findUser(Long id) {
        Optional<User> user = userRepository.findById(id);
        if (user.isEmpty()) {
            throw new ResourceNotFoundException("User", id);
        }
        return user.get();
    }
}
