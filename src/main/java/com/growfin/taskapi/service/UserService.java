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

import java.util.Set;

/**
 * Business rules for users.
 * <p>
 * Transactions: @Transactional(readOnly = true) on the class means every method
 * runs inside a database transaction. Methods that change data add their own
 * @Transactional (read + write). If a method throws, all its changes are undone.
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "name", "email", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;

    public UserService(UserRepository userRepository, TaskRepository taskRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
    }

    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        // Emails are stored in lower case, so "Asha@x.com" and "asha@x.com" are the same email.
        String email = request.email().trim().toLowerCase();
        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        try {
            User saved = userRepository.save(new User(request.name().trim(), email));
            log.info("Created user id={}", saved.getId());
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Two requests with the same email can pass the check above at the same moment.
            // The UNIQUE constraint in the database stops the second one -> same 409 error.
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

        // The client sends the version it last read. If it is different now,
        // someone else changed the user in the meantime -> 409, don't overwrite.
        if (!user.getVersion().equals(request.version())) {
            throw new VersionConflictException("User", id, request.version(), user.getVersion());
        }

        // Only a NEW email can clash with another user. Keeping your own email is always fine.
        String email = request.email().trim().toLowerCase();
        boolean emailChanged = !email.equals(user.getEmail());
        if (emailChanged && userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        user.setName(request.name().trim());
        user.setEmail(email);

        try {
            // saveAndFlush runs the UPDATE now (not at the end of the transaction),
            // so the response shows the new version and a database error lands in this try block.
            User saved = userRepository.saveAndFlush(user);
            log.info("Updated user id={} newVersion={}", id, saved.getVersion());
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Same as in createUser: another request took this email a moment ago.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    @Transactional
    public void deleteUser(Long id) {
        User user = findUserOrThrow(id);

        // A user who still owns tasks can't be deleted: the tasks would have no owner.
        if (taskRepository.existsByUserId(id)) {
            throw new ResourceInUseException("User with id " + id
                    + " still has tasks. Delete or reassign the tasks first.");
        }

        userRepository.delete(user);
        log.info("Deleted user id={}", id);
    }

    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }
}
