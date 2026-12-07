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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Set;

/**
 * Business rules for users.
 * <p>
 * Transactions: the class is {@code @Transactional(readOnly = true)}, so every
 * read runs in a read-only transaction (Hibernate skips dirty checking, which
 * is faster). Methods that write override it with plain {@code @Transactional}.
 * If a write method throws, everything it did is rolled back (ACID atomicity).
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "name", "email", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;

    /** Constructor injection: dependencies are final and the class is easy to unit test. */
    public UserService(UserRepository userRepository, TaskRepository taskRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        try {
            User saved = userRepository.save(new User(request.name().trim(), email));
            log.info("Created user id={}", saved.getId());
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Two requests with the same email can both pass the check above at the
            // same moment. The UNIQUE constraint in the database stops the second
            // one; we turn that database error into the same friendly 409.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    public UserResponse getUser(Long id) {
        return UserMapper.toResponse(findUserOrThrow(id));
    }

    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);
        Page<UserResponse> page = userRepository.findAll(pageable).map(UserMapper::toResponse);
        return PageResponse.from(page);
    }

    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUserOrThrow(id);
        if (!user.getVersion().equals(request.version())) {
            throw new VersionConflictException("User", id, request.version(), user.getVersion());
        }

        // Only a NEW email can clash with another user. Keeping your own email is always fine.
        String email = normalizeEmail(request.email());
        boolean emailChanged = !email.equals(user.getEmail());
        if (emailChanged && userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        user.setName(request.name().trim());
        user.setEmail(email);

        try {
            // saveAndFlush sends the UPDATE now (not at commit), so:
            //  1. the response contains the new version and updatedAt, and
            //  2. a database error is thrown HERE, inside our try block.
            User saved = userRepository.saveAndFlush(user);
            log.info("Updated user id={} newVersion={}", id, saved.getVersion());
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Same race as in createUser: another request took this email a moment ago.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    @Transactional
    public void deleteUser(Long id) {
        User user = findUserOrThrow(id);
        if (taskRepository.existsByUserId(id)) {
            throw new ResourceInUseException("User with id " + id
                    + " still has tasks. Delete or reassign the tasks first.");
        }
        try {
            userRepository.delete(user);
            userRepository.flush(); // run the DELETE now so a database error lands in this try block
            log.info("Deleted user id={}", id);
        } catch (DataIntegrityViolationException ex) {
            // A task was created for this user between our check and the DELETE.
            // The foreign key (ON DELETE RESTRICT) blocked the delete.
            throw new ResourceInUseException("User with id " + id
                    + " still has tasks. Delete or reassign the tasks first.");
        }
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }

    /** Emails are case-insensitive, so we always store them trimmed and in lower case. */
    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
