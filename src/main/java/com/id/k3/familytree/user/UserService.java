package com.id.k3.familytree.user;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.dto.ChangePasswordRequest;
import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdatePasswordRequest;
import com.id.k3.familytree.user.dto.UpdateUserRequest;
import com.id.k3.familytree.user.dto.UserResponse;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing user accounts, credentials, and initial/single-family memberships.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class UserService {

    private final AppUserRepository userRepository;
    private final FamilyMembershipRepository membershipRepository;
    private final PersonRepository personRepository;
    private final FamilyRepository familyRepository;
    private final FamilyContextService familyContextService;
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

        boolean isGlobalAdmin = request.role() == UserRole.ADMIN;
        Family targetFamily = null;
        if (isGlobalAdmin) {
            if (!familyContextService.isGlobalAdmin()) {
                throw new AccessDeniedException("Only global ADMIN users can assign the ADMIN role");
            }
            if (request.familyId() != null) {
                throw new DomainValidationException("Global ADMIN users must not be assigned to a specific family");
            }
            if (request.personId() != null) {
                throw new DomainValidationException("Global ADMIN users cannot be linked to a person");
            }
        } else {
            Long targetFamilyId = resolveTargetFamilyIdForNonAdmin(request.familyId());
            targetFamily = familyRepository
                    .findById(targetFamilyId)
                    .orElseThrow(() -> new ResourceNotFoundException("Family not found with id: " + targetFamilyId));
            validatePersonLink(request.personId(), targetFamilyId, null);
        }

        boolean enabled = request.enabled() == null || request.enabled();
        AppUser newUser = new AppUser(
                normalizedUsername,
                passwordEncoder.encode(request.password()),
                request.fullName().trim(),
                normalizedEmail,
                isGlobalAdmin,
                enabled);
        newUser.setMustChangePassword(true);
        AppUser savedUser = userRepository.save(newUser);

        List<FamilyMembership> memberships = List.of();
        if (targetFamily != null) {
            FamilyRole familyRole = FamilyRole.fromUserRole(request.role());
            Map<ControllerModule, AccessLevel> effectiveAccess =
                    resolveAccessForFamilyRole(familyRole, request.controllerAccess());
            FamilyMembership savedMembership = membershipRepository.save(new FamilyMembership(
                    savedUser, targetFamily, familyRole, request.personId(), effectiveAccess));
            memberships = List.of(savedMembership);
        }

        log.info(
                "Created user userId={} username={} globalAdmin={} familyId={}",
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.isGlobalAdmin(),
                targetFamily != null ? targetFamily.getId() : null);
        return userMapper.toResponse(
                savedUser, memberships, targetFamily != null ? targetFamily.getId() : null);
    }

    @Transactional(readOnly = true)
    public UserResponse getById(Long id) {
        AppUser user = findAccessibleUserOrThrow(id);
        Long contextFamilyId = resolveVisibleContextFamilyId();
        List<FamilyMembership> memberships = loadVisibleMemberships(user.getId(), contextFamilyId);
        return userMapper.toResponse(user, memberships, contextFamilyId);
    }

    @Transactional(readOnly = true)
    public UserResponse getByUsername(String username) {
        String normalized = normalizeRequired(username);
        AppUser user = userRepository
                .findByUsernameIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + normalized));
        List<FamilyMembership> memberships = membershipRepository.findByUserIdOrderByFamilyIdAsc(user.getId());
        Long contextFamilyId = familyContextService.getCurrentFamilyId().orElse(null);
        return userMapper.toResponse(user, memberships, contextFamilyId);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Pageable pageable) {
        return list(null, pageable);
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> list(Long familyId, Pageable pageable) {
        Page<AppUser> page;
        Long filterFamilyId;
        if (familyContextService.isGlobalAdmin()) {
            filterFamilyId = familyId;
            page = familyId != null
                    ? userRepository.findAllByFamilyId(familyId, pageable)
                    : userRepository.findAll(pageable);
        } else {
            Long currentFamilyId = familyContextService.requireCurrentFamilyId();
            if (familyId != null && !Objects.equals(familyId, currentFamilyId)) {
                throw new AccessDeniedException("Cannot list users from another family");
            }
            filterFamilyId = currentFamilyId;
            page = userRepository.findAllByFamilyId(currentFamilyId, pageable);
        }

        if (page.isEmpty()) {
            return page.map(u -> userMapper.toResponse(u, List.of(), filterFamilyId));
        }

        List<Long> userIds = page.getContent().stream().map(AppUser::getId).toList();
        Map<Long, List<FamilyMembership>> membershipsByUserId = membershipRepository
                .findByUserIdInOrderByUserIdAscFamilyIdAsc(userIds)
                .stream()
                .filter(m -> familyContextService.isGlobalAdmin()
                        || Objects.equals(m.getFamily().getId(), filterFamilyId))
                .collect(Collectors.groupingBy(m -> m.getUser().getId()));

        return page.map(u -> userMapper.toResponse(
                u, membershipsByUserId.getOrDefault(u.getId(), List.of()), filterFamilyId));
    }

    @Transactional
    public UserResponse update(Long id, UpdateUserRequest request) {
        AppUser user = findAccessibleUserOrThrow(id);
        ensureCanModifyAccount(user);

        String normalizedEmail = normalizeOptionalEmail(request.email());
        if (normalizedEmail != null && userRepository.existsByEmailIgnoreCaseAndIdNot(normalizedEmail, id)) {
            throw new ResourceConflictException("User already exists with email: " + normalizedEmail);
        }

        boolean targetGlobalAdmin = request.role() == UserRole.ADMIN;
        if (targetGlobalAdmin && !familyContextService.isGlobalAdmin()) {
            throw new AccessDeniedException("Only global ADMIN users can assign the ADMIN role");
        }

        boolean losingActiveAdmin = user.isGlobalAdmin()
                && user.isEnabled()
                && (!targetGlobalAdmin || !request.enabled());
        if (losingActiveAdmin && userRepository.countByGlobalAdminTrueAndEnabledTrue() <= 1) {
            throw new DomainValidationException("Cannot demote or disable the last active ADMIN user");
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(normalizedEmail);
        user.setGlobalAdmin(targetGlobalAdmin);
        user.setEnabled(request.enabled());
        AppUser savedUser = userRepository.save(user);

        Long contextFamilyId = resolveVisibleContextFamilyId();
        List<FamilyMembership> currentMemberships = membershipRepository.findByUserIdOrderByFamilyIdAsc(id);

        if (targetGlobalAdmin) {
            if (request.familyId() != null) {
                throw new DomainValidationException("Global ADMIN users must not be assigned to a specific family");
            }
            if (!currentMemberships.isEmpty()) {
                membershipRepository.deleteAll(currentMemberships);
                currentMemberships = List.of();
            }
        } else {
            Long targetFamilyId = resolveTargetFamilyIdForNonAdmin(request.familyId());
            FamilyMembership existingMembership = currentMemberships.stream()
                    .filter(m -> Objects.equals(m.getFamily().getId(), targetFamilyId))
                    .findFirst()
                    .orElse(null);

            validatePersonLink(
                    request.personId(),
                    targetFamilyId,
                    existingMembership != null ? existingMembership.getId() : null);

            FamilyRole familyRole = FamilyRole.fromUserRole(request.role());
            Map<ControllerModule, AccessLevel> effectiveAccess =
                    resolveAccessForFamilyRole(familyRole, request.controllerAccess());

            if (existingMembership != null) {
                existingMembership.setRole(familyRole);
                existingMembership.setPersonId(request.personId());
                existingMembership.replaceControllerAccess(effectiveAccess);
                membershipRepository.save(existingMembership);
            } else {
                Family targetFamily = familyRepository
                        .findById(targetFamilyId)
                        .orElseThrow(() -> new ResourceNotFoundException("Family not found with id: " + targetFamilyId));
                membershipRepository.save(new FamilyMembership(
                        savedUser, targetFamily, familyRole, request.personId(), effectiveAccess));
            }
            contextFamilyId = targetFamilyId;
            currentMemberships = loadVisibleMemberships(id, contextFamilyId);
        }

        log.info(
                "Updated user userId={} globalAdmin={} enabled={}",
                savedUser.getId(),
                savedUser.isGlobalAdmin(),
                savedUser.isEnabled());
        return userMapper.toResponse(savedUser, currentMemberships, contextFamilyId);
    }

    @Transactional
    public UserResponse updateControllerAccess(Long id, UpdateControllerAccessRequest request) {
        AppUser user = findAccessibleUserOrThrow(id);
        if (user.isGlobalAdmin()) {
            throw new DomainValidationException(
                    "Controller access cannot be restricted for ADMIN users; they always have full access");
        }

        FamilyMembership membership = resolveSingleTargetMembership(id);
        if (membership.getRole() == FamilyRole.FAMILY_ADMIN) {
            throw new DomainValidationException(
                    "Controller access cannot be restricted for FAMILY_ADMIN users; they always have full access");
        }

        membership.replaceControllerAccess(request.controllerAccess());
        membershipRepository.save(membership);

        Long familyId = membership.getFamily().getId();
        log.info(
                "Updated controller access userId={} familyId={} modules={}",
                id,
                familyId,
                membership.getControllerAccess().keySet());
        return userMapper.toResponse(user, loadVisibleMemberships(id, familyId), familyId);
    }

    @Transactional
    public void updatePassword(Long id, UpdatePasswordRequest request) {
        AppUser user = findAccessibleUserOrThrow(id);
        ensureCanModifyAccount(user);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.resetLoginLockout();
        user.setMustChangePassword(true);
        userRepository.save(user);
        log.info("Updated password userId={}", id);
    }

    @Transactional
    public void changeOwnPassword(String username, ChangePasswordRequest request) {
        String normalized = normalizeRequired(username);
        AppUser user = userRepository
                .findByUsernameIgnoreCase(normalized)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + normalized));
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new DomainValidationException("Current password is incorrect");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new DomainValidationException("New password must be different from the current password");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setMustChangePassword(false);
        userRepository.save(user);
        log.info("Changed own password userId={}", user.getId());
    }

    @Transactional
    public UserResponse unlock(Long id) {
        AppUser user = findAccessibleUserOrThrow(id);
        ensureCanModifyAccount(user);
        user.resetLoginLockout();
        AppUser saved = userRepository.save(user);
        log.info("Unlocked user login userId={}", id);
        Long contextFamilyId = resolveVisibleContextFamilyId();
        return userMapper.toResponse(saved, loadVisibleMemberships(id, contextFamilyId), contextFamilyId);
    }

    @Transactional
    public void delete(Long id) {
        AppUser user = findAccessibleUserOrThrow(id);
        ensureCanModifyAccount(user);
        if (user.isGlobalAdmin()
                && user.isEnabled()
                && userRepository.countByGlobalAdminTrueAndEnabledTrue() <= 1) {
            throw new DomainValidationException("Cannot delete the last active ADMIN user");
        }
        userRepository.delete(user);
        log.info("Deleted user userId={}", id);
    }

    private FamilyMembership resolveSingleTargetMembership(Long userId) {
        Long activeFamilyId = familyContextService.getCurrentFamilyId().orElse(null);
        if (activeFamilyId != null) {
            return membershipRepository
                    .findByUserIdAndFamilyId(userId, activeFamilyId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "User membership not found for userId: " + userId + " in family: " + activeFamilyId));
        }
        List<FamilyMembership> memberships = membershipRepository.findByUserIdOrderByFamilyIdAsc(userId);
        if (memberships.size() == 1) {
            return memberships.getFirst();
        }
        throw new DomainValidationException(
                "User belongs to multiple families; use PATCH /families/{familyId}/memberships/{membershipId}/controller-access");
    }

    private void ensureCanModifyAccount(AppUser targetUser) {
        if (familyContextService.isGlobalAdmin()) {
            return;
        }
        if (targetUser.isGlobalAdmin() || membershipRepository.countByUserId(targetUser.getId()) > 1) {
            throw new AccessDeniedException(
                    "Cannot modify a user account shared across multiple families; manage their family membership instead");
        }
    }

    private Long resolveTargetFamilyIdForNonAdmin(Long requestedFamilyId) {
        if (!familyContextService.isGlobalAdmin()) {
            Long callerFamilyId = familyContextService.requireCurrentFamilyId();
            if (requestedFamilyId != null && !Objects.equals(requestedFamilyId, callerFamilyId)) {
                throw new AccessDeniedException("Cannot assign a user to a different family");
            }
            return callerFamilyId;
        }
        Long effectiveFamilyId = requestedFamilyId != null
                ? requestedFamilyId
                : familyContextService.getCurrentFamilyId().orElse(null);
        if (effectiveFamilyId == null) {
            throw new DomainValidationException("familyId is required for non-ADMIN users");
        }
        return effectiveFamilyId;
    }

    private void validatePersonLink(Long personId, Long targetFamilyId, Long excludeMembershipId) {
        if (personId == null) {
            return;
        }
        if (!personRepository.existsByIdAndFamilyId(personId, targetFamilyId)) {
            throw new ResourceNotFoundException("Person not found with id: " + personId);
        }
        boolean alreadyLinked = excludeMembershipId == null
                ? membershipRepository.existsByPersonId(personId)
                : membershipRepository.existsByPersonIdAndIdNot(personId, excludeMembershipId);
        if (alreadyLinked) {
            throw new ResourceConflictException("Person is already linked to another user: " + personId);
        }
    }

    private AppUser findAccessibleUserOrThrow(Long id) {
        if (familyContextService.isGlobalAdmin()) {
            return userRepository
                    .findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
        }
        Long currentFamilyId = familyContextService.requireCurrentFamilyId();
        return membershipRepository
                .findByUserIdAndFamilyId(id, currentFamilyId)
                .map(FamilyMembership::getUser)
                .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + id));
    }

    private List<FamilyMembership> loadVisibleMemberships(Long userId, Long contextFamilyId) {
        if (familyContextService.isGlobalAdmin()) {
            return membershipRepository.findByUserIdOrderByFamilyIdAsc(userId);
        }
        if (contextFamilyId == null) {
            return List.of();
        }
        return membershipRepository
                .findByUserIdAndFamilyId(userId, contextFamilyId)
                .map(List::of)
                .orElse(List.of());
    }

    private Long resolveVisibleContextFamilyId() {
        return familyContextService.getCurrentFamilyId().orElse(null);
    }

    private Map<ControllerModule, AccessLevel> resolveAccessForFamilyRole(
            FamilyRole role, Map<ControllerModule, AccessLevel> requestedAccess) {
        if (role == FamilyRole.FAMILY_ADMIN) {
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
