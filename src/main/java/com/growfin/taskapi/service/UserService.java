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
 * @Transactional is on every method that CHANGES data: either all of its
 * changes are saved, or (if it throws an exception) none of them are.
 */
@Service
public class UserService {

    private static final Logger log = LoggerFactory.getLogger(UserService.class);

    /** The only fields a client may sort users by, e.g. ?sort=name,asc */
    private static final Set<String> SORTABLE_FIELDS = Set.of("id", "name", "email", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final TaskRepository taskRepository;

    public UserService(UserRepository userRepository, TaskRepository taskRepository) {
        this.userRepository = userRepository;
        this.taskRepository = taskRepository;
    }

    /** Creates a user. The email must not be used yet (otherwise 409). */
    @Transactional
    public UserResponse createUser(CreateUserRequest request) {
        // Emails are stored in lower case, so "Asha@x.com" and "asha@x.com" count as the same email.
        String email = request.email().trim().toLowerCase();

        if (userRepository.existsByEmail(email)) {
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }

        try {
            User saved = userRepository.save(new User(request.name().trim(), email));
            log.info("Created user id={}", saved.getId());
            return UserMapper.toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            // Rare case: two requests with the same email arrived at the same moment and both
            // passed the check above. The UNIQUE rule in the database stops the second one.
            throw new DuplicateResourceException("A user with email '" + email + "' already exists");
        }
    }

    /** Returns one user (404 if the id doesn't exist). */
    public UserResponse getUser(Long id) {
        User user = findUserOrThrow(id);
        return UserMapper.toResponse(user);
    }

    /** Returns one page of users. */
    public PageResponse<UserResponse> listUsers(Pageable pageable) {
        SortValidator.validate(pageable, SORTABLE_FIELDS);

        Page<User> users = userRepository.findAll(pageable);
        Page<UserResponse> page = users.map(user -> UserMapper.toResponse(user)); // entity -> response DTO
        return PageResponse.from(page);
    }

    /** Updates name and email. The client must send the version it last read (otherwise 409). */
    @Transactional
    public UserResponse updateUser(Long id, UpdateUserRequest request) {
        User user = findUserOrThrow(id);

        // A different version means someone else changed this user after the client read it.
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

        // saveAndFlush writes to the database right now, so the response already shows the new version.
        User saved = userRepository.saveAndFlush(user);
        log.info("Updated user id={} newVersion={}", id, saved.getVersion());
        return UserMapper.toResponse(saved);
    }

    /** Deletes a user. Not allowed while the user still has tasks (409). */
    @Transactional
    public void deleteUser(Long id) {
        User user = findUserOrThrow(id);

        if (taskRepository.existsByUserId(id)) {
            throw new ResourceInUseException("User with id " + id
                    + " still has tasks. Delete or reassign the tasks first.");
        }

        userRepository.delete(user);
        log.info("Deleted user id={}", id);
    }

    /** Finds a user, or throws ResourceNotFoundException (which becomes 404). */
    private User findUserOrThrow(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User", id));
    }
}
