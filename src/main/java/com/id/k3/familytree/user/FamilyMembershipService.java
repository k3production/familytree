package com.id.k3.familytree.user;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.user.dto.CreateFamilyMembershipRequest;
import com.id.k3.familytree.user.dto.FamilyMembershipResponse;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdateFamilyMembershipRequest;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing {@link FamilyMembership} associations between users and families.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class FamilyMembershipService {

    private final FamilyMembershipRepository membershipRepository;
    private final AppUserRepository userRepository;
    private final FamilyRepository familyRepository;
    private final PersonRepository personRepository;
    private final FamilyContextService familyContextService;

    @Transactional
    public FamilyMembershipResponse create(Long familyId, CreateFamilyMembershipRequest request) {
        Family family = familyRepository
                .findById(familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Family not found with id: " + familyId));

        AppUser user = resolveUserForCreate(request);
        if (user.isGlobalAdmin()) {
            throw new DomainValidationException(
                    "Global ADMIN users already have access to all families and cannot be assigned family memberships");
        }
        if (membershipRepository.existsByUserIdAndFamilyId(user.getId(), familyId)) {
            throw new ResourceConflictException(
                    "User '" + user.getUsername() + "' is already a member of family: " + familyId);
        }

        validatePersonLink(request.personId(), familyId, null);

        Map<ControllerModule, AccessLevel> effectiveAccess =
                resolveAccessForRole(request.role(), request.controllerAccess());
        FamilyMembership saved = membershipRepository.save(
                new FamilyMembership(user, family, request.role(), request.personId(), effectiveAccess));

        log.info(
                "Created family membership membershipId={} userId={} familyId={} role={} personId={}",
                saved.getId(),
                user.getId(),
                familyId,
                saved.getRole(),
                saved.getPersonId());
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<FamilyMembershipResponse> listByFamily(Long familyId, Pageable pageable) {
        ensureCanManageFamily(familyId);
        return membershipRepository.findByFamilyId(familyId, pageable).map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public FamilyMembershipResponse getById(Long familyId, Long membershipId) {
        ensureCanManageFamily(familyId);
        return toResponse(findMembershipOrThrow(familyId, membershipId));
    }

    @Transactional
    public FamilyMembershipResponse update(
            Long familyId, Long membershipId, UpdateFamilyMembershipRequest request) {
        ensureCanManageFamily(familyId);
        FamilyMembership membership = findMembershipOrThrow(familyId, membershipId);

        validatePersonLink(request.personId(), familyId, membershipId);

        membership.setRole(request.role());
        membership.setPersonId(request.personId());
        membership.replaceControllerAccess(resolveAccessForRole(request.role(), request.controllerAccess()));

        FamilyMembership saved = membershipRepository.save(membership);
        log.info(
                "Updated family membership membershipId={} familyId={} role={} personId={}",
                saved.getId(),
                familyId,
                saved.getRole(),
                saved.getPersonId());
        return toResponse(saved);
    }

    @Transactional
    public FamilyMembershipResponse updateControllerAccess(
            Long familyId, Long membershipId, UpdateControllerAccessRequest request) {
        ensureCanManageFamily(familyId);
        FamilyMembership membership = findMembershipOrThrow(familyId, membershipId);
        if (membership.getRole() == FamilyRole.FAMILY_ADMIN) {
            throw new DomainValidationException(
                    "Controller access cannot be restricted for FAMILY_ADMIN memberships; they always have full access");
        }

        membership.replaceControllerAccess(request.controllerAccess());
        FamilyMembership saved = membershipRepository.save(membership);
        log.info(
                "Updated membership controller access membershipId={} familyId={} modules={}",
                saved.getId(),
                familyId,
                saved.getControllerAccess().keySet());
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long familyId, Long membershipId) {
        ensureCanManageFamily(familyId);
        FamilyMembership membership = findMembershipOrThrow(familyId, membershipId);
        membershipRepository.delete(membership);
        log.info(
                "Deleted family membership membershipId={} userId={} familyId={}",
                membershipId,
                membership.getUser().getId(),
                familyId);
    }

    public FamilyMembershipResponse toResponse(FamilyMembership membership) {
        return new FamilyMembershipResponse(
                membership.getId(),
                membership.getUser().getId(),
                membership.getUser().getUsername(),
                membership.getUser().getFullName(),
                membership.getFamily().getId(),
                membership.getFamily().getName(),
                membership.getRole(),
                membership.getPersonId(),
                membership.getControllerAccess(),
                membership.getCreatedAt(),
                membership.getUpdatedAt());
    }

    private AppUser resolveUserForCreate(CreateFamilyMembershipRequest request) {
        if (request.userId() != null) {
            return userRepository
                    .findById(request.userId())
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with id: " + request.userId()));
        }
        if (request.username() != null && !request.username().isBlank()) {
            String normalized = request.username().trim().toLowerCase(Locale.ROOT);
            return userRepository
                    .findByUsernameIgnoreCase(normalized)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found with username: " + normalized));
        }
        throw new DomainValidationException("Either userId or username is required");
    }

    private void ensureCanManageFamily(Long targetFamilyId) {
        if (familyContextService.isGlobalAdmin()) {
            if (!familyRepository.existsById(targetFamilyId)) {
                throw new ResourceNotFoundException("Family not found with id: " + targetFamilyId);
            }
            return;
        }
        Long currentFamilyId = familyContextService.requireCurrentFamilyId();
        if (!Objects.equals(currentFamilyId, targetFamilyId)) {
            throw new ResourceNotFoundException("Family not found with id: " + targetFamilyId);
        }
    }

    private FamilyMembership findMembershipOrThrow(Long familyId, Long membershipId) {
        return membershipRepository
                .findByIdAndFamilyId(membershipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Family membership not found with id: " + membershipId + " in family: " + familyId));
    }

    private void validatePersonLink(Long personId, Long familyId, Long excludeMembershipId) {
        if (personId == null) {
            return;
        }
        if (!personRepository.existsByIdAndFamilyId(personId, familyId)) {
            throw new ResourceNotFoundException("Person not found with id: " + personId);
        }
        boolean alreadyLinked = excludeMembershipId == null
                ? membershipRepository.existsByPersonId(personId)
                : membershipRepository.existsByPersonIdAndIdNot(personId, excludeMembershipId);
        if (alreadyLinked) {
            throw new ResourceConflictException("Person is already linked to another user: " + personId);
        }
    }

    private Map<ControllerModule, AccessLevel> resolveAccessForRole(
            FamilyRole role, Map<ControllerModule, AccessLevel> requestedAccess) {
        if (role == FamilyRole.FAMILY_ADMIN) {
            return Map.of();
        }
        return requestedAccess != null ? requestedAccess : Map.of();
    }
}
