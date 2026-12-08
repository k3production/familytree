package com.id.k3.familytree.user;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdatePasswordRequest;
import com.id.k3.familytree.user.dto.UpdateUserRequest;
import com.id.k3.familytree.user.dto.UserResponse;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing users, roles, credentials, and per-controller access settings.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class UserService {

    private final AppUserRepository userRepository;
    private final AppUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String normalizedUsername = normalizeRequired(request.username());
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            throw new ResourceConflictException("User already exists with username: " + normalizedUsername);
        }

        String normalizedEmail = normalizeOptionalEmail(request.email());
        if (normalizedEmail != null && userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new ResourceConflictException("User already exists with email: " + normalizedEmail);
        }

        boolean enabled = request.enabled() == null || request.enabled();
        Map<ControllerModule, AccessLevel> effectiveAccess = resolveAccessForRole(request.role(), request.controllerAccess());

        AppUser user = new AppUser(
                normalizedUsername,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                normalizedEmail,
                request.role(),
                enabled,
                effectiveAccess);

        AppUser saved = userRepository.save(user);
        log.info("Created user userId={} username={} role={}", saved.getId(), saved.getUsername(), saved.getRole());
        return userMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        return userMapper.toResponse(findWithAccessOrThrow(id));
    }

    @Transactional(readOnly = true)
    public UserResponse getByUsername(String username) {
        String normalized = normalizeRequired(username);
        AppUser user = userRepository
                .findByUsernameIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + normalized));
        return userMapper.toResponse(user);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return userRepository.findAll(pageable).map(userMapper::toResponse);
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        AppUser user = findWithAccessOrThrow(id);

        String normalizedEmail = normalizeOptionalEmail(request.email());
        if (normalizedEmail != null && userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new ResourceConflictException("User already exists with email: " + normalizedEmail);
        }

        boolean losingActiveAdmin = user.getRole() == UserRole.ADMIN
                && user.isEnabled()
                && (request.role() != UserRole.ADMIN || !request.enabled());
        if (losingActiveAdmin && userRepository.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
            throw new DomainValidationException("Cannot demote or disable the last active ADMIN user");
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setRole(request.role());
        user.setEnabled(request.enabled());
        user.replaceControllerAccess(resolveAccessForRole(request.role(), request.controllerAccess()));

        AppUser saved = userRepository.save(user);
        log.info("Updated user userId={} role={} enabled={}", saved.getId(), saved.getRole(), saved.isEnabled());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public UserResponse updateControllerAccess(Long id, UpdateControllerAccessRequest request) {
        AppUser user = findWithAccessOrThrow(id);
        if (user.getRole() == UserRole.ADMIN) {
            throw new DomainValidationException(
                    "Controller access cannot be restricted for ADMIN users; ADMIN always has full access");
        }

        user.replaceControllerAccess(request.controllerAccess());
        AppUser saved = userRepository.save(user);
        log.info("Updated controller access userId={} modules={}", saved.getId(), saved.getControllerAccess().keySet());
        return userMapper.toResponse(saved);
    }

    @Transactional
    public void updatePassword(Long id, UpdatePasswordRequest request) {
        AppUser user = findWithAccessOrThrow(id);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        userRepository.save(user);
        log.info("Updated password userId={}", id);
    }

    @Transactional
    public void delete(Long id) {
        AppUser user = findWithAccessOrThrow(id);
        if (user.getRole() == UserRole.ADMIN
                && user.isEnabled()
                && userRepository.countByRoleAndEnabledTrue(UserRole.ADMIN) <= 1) {
            throw new DomainValidationException("Cannot delete the last active ADMIN user");
        }
        userRepository.delete(user);
        log.info("Deleted user userId={}", id);
    }

    private AppUser findWithAccessOrThrow(Long id) {
        return userRepository
                .findWithAccessById(id)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private Map<ControllerModule, AccessLevel> resolveAccessForRole(
            UserRole role, Map<ControllerModule, AccessLevel> requestedAccess) {
        if (role == UserRole.ADMIN) {
            return Map.of();
        }
        return requestedAccess != null ? requestedAccess : Map.of();
    }

    private String normalizeRequired(String value) {
        return value.trim().toLowerCase(Locale.ROOT);
    }

    private String normalizeOptionalEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
