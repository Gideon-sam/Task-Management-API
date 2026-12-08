package com.growfin.taskapi.service;

import com.growfin.taskapi.dto.request.CreateUserRequest;
import com.growfin.taskapi.dto.request.UpdateUserRequest;
import com.growfin.taskapi.dto.response.PageResponse;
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
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.Set;

/**
 * Business rules for users.
 * <p>
 * @Transactional = all changes of the method are saved together,
 * or none of them if an exception is thrown.
 */
@Service
public class UserService {

    /** Fields a client may sort by, e.g. ?sort=name,asc */
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "name", "email", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;

    public UserService(UserRepository userRepository, TaskRepository taskRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
    }

    /** Create a user. The email must not be used yet. */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        // Store emails in lower case, so "Asha@x.com" and "asha@x.com" are the same email.
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        try {
            User user = new User(request.name().trim(), email);
            User saved = userRepository.save(user);
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Two requests with the same email at the same moment: the database UNIQUE rule stops the second one.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    /** Get one user. */
    public UserResponse getUser(Long id) {
        User user = findUser(id);
        return UserMapper.toResponse(user);
    }

    /** Get one page of users. */
    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);

        Page<User> users = userRepository.findAll(pageable);
        Page<UserResponse> page = users.map(user -> UserMapper.toResponse(user));
        return PageResponse.from(page);
    }

    /** Update name and email. The client must send the version it last read. */
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUser(id);

        // Different version = someone else changed this user after the client read it.
        if (!user.getVersion().equals(request.version())) {
            throw new VersionConflictException("User", id, request.version(), user.getVersion());
        }

        // Only check for duplicates if the email really changes.
        String email = request.email().trim().toLowerCase();
        if (!email.equals(user.getEmail()) && userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        user.setName(request.name().trim());
        user.setEmail(email);

        // saveAndFlush = save now, so the response already shows the new version.
        User saved = userRepository.saveAndFlush(user);
        return UserMapper.toResponse(saved);
    }

    /** Delete a user. Not allowed while the user still has tasks. */
    @Transactional
    public void deleteUser(Long id) {
        User user = findUser(id);

        if (taskRepository.existsByUserId(id)) {
            throw new ResourceInUseException("User with id " + id + " still has tasks. Delete or reassign them first.");
        }

        userRepository.delete(user);
    }

    /** Find a user by id, or throw ResourceNotFoundException (= 404). */
    private User findUser(Long id) {
        Optional<User> user = userRepository.findById(id);
        if (user.isEmpty()) {
            throw new ResourceNotFoundException("User", id);
        }
        return user.get();
    }
}
