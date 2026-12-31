package com.id.k3.familytree.security;

import com.id.k3.familytree.person.PiiVisibility;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository.SpouseVisibilityProjection;
import com.id.k3.familytree.relationship.PartnershipStatus;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Masks sensitive person PII fields (exact date of birth and address) for living persons
 * ({@code dateOfDeath == null}) unless:
 * <ul>
 *   <li>the current caller holds {@code ROLE_ADMIN} or {@code ACCESS_PERSON_PII_READ},</li>
 *   <li>the target person's {@link PiiVisibility} is {@link PiiVisibility#UNMASKED_TO_ALL}, or</li>
 *   <li>the caller is linked to a {@code Person} and the target is themselves, any ancestor,
 *       any descendant, their own current {@link PartnershipStatus#SPOUSE}, or a descendant's
 *       current {@link PartnershipStatus#SPOUSE} with {@link PiiVisibility#UNMASKED_TO_PARENTS}.</li>
 * </ul>
 * Also provides centralized authority checks for PII write and photo read access.
 */
@RequiredArgsConstructor
@Service
public class PiiMaskingService {

    public static final String MASKED_ADDRESS = "***";

    private final ParentChildRelationshipRepository parentChildRepository;
    private final PartnershipRelationshipRepository partnershipRepository;

    public boolean canReadFullPii() {
        return hasAdminOrAuthority(ControllerModule.PERSON_PII.readAuthority());
    }

    public boolean canWriteFullPii() {
        return hasAdminOrAuthority(ControllerModule.PERSON_PII.writeAuthority());
    }

    public boolean canReadPhotos() {
        return hasAdminOrAuthority(ControllerModule.PHOTO.readAuthority());
    }

    public Optional<Long> getCurrentUserPersonId() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return Optional.empty();
        }
        if (authentication.getPrincipal() instanceof AppUserDetails userDetails) {
            return Optional.ofNullable(userDetails.getPersonId());
        }
        return Optional.empty();
    }

    /**
     * Resolves all person IDs whose PII should be unmasked for the current authenticated user
     * based on their linked person's lineage and active spouse relationships.
     * Returns an empty set without querying the database when the caller already has full PII
     * read privileges or is not linked to a person.
     */
    public Set<Long> resolveUnmaskedPersonIdsForCurrentUser() {
        if (canReadFullPii()) {
            return Set.of();
        }
        Optional<Long> callerPersonIdOpt = getCurrentUserPersonId();
        if (callerPersonIdOpt.isEmpty()) {
            return Set.of();
        }
        Long callerPersonId = callerPersonIdOpt.get();

        Set<Long> unmasked = new HashSet<>();
        unmasked.add(callerPersonId);

        Set<Long> ancestors = collectRelatives(callerPersonId, true);
        unmasked.addAll(ancestors);

        Set<Long> descendants = collectRelatives(callerPersonId, false);
        unmasked.addAll(descendants);

        Set<Long> spouseQuerySeeds = new HashSet<>(descendants);
        spouseQuerySeeds.add(callerPersonId);

        List<SpouseVisibilityProjection> activePartnerships =
                partnershipRepository.findSpouseVisibilityByPersonIdsAndStatus(
                        spouseQuerySeeds, PartnershipStatus.SPOUSE);
        for (SpouseVisibilityProjection partnership : activePartnerships) {
            Long personAId = partnership.personAId();
            Long personBId = partnership.personBId();

            if (callerPersonId.equals(personAId)) {
                unmasked.add(personBId);
            } else if (callerPersonId.equals(personBId)) {
                unmasked.add(personAId);
            }

            if (descendants.contains(personAId) && isUnmaskedToParents(partnership.personBPiiVisibility())) {
                unmasked.add(personBId);
            }
            if (descendants.contains(personBId) && isUnmaskedToParents(partnership.personAPiiVisibility())) {
                unmasked.add(personAId);
            }
        }

        return Collections.unmodifiableSet(unmasked);
    }

    public PersonResponse mask(PersonResponse response) {
        if (shouldSkipMasking(response)) {
            return response;
        }
        Set<Long> unmaskedPersonIds = resolveUnmaskedPersonIdsForCurrentUser();
        return mask(response, unmaskedPersonIds);
    }

    public PersonResponse mask(PersonResponse response, Set<Long> unmaskedPersonIds) {
        if (shouldSkipMasking(response)
                || (unmaskedPersonIds != null && unmaskedPersonIds.contains(response.id()))) {
            return response;
        }
        return new PersonResponse(
                response.id(),
                response.fullName(),
                maskDateOfBirth(response.dateOfBirth()),
                response.dateOfDeath(),
                response.placeOfBirth(),
                response.sex(),
                response.alias(),
                maskAddress(response.address()),
                response.piiVisibility(),
                response.additionalFields() == null
                        ? List.of()
                        : response.additionalFields().stream()
                                .filter(field -> !field.sensitive())
                                .toList(),
                response.photos());
    }

    public PersonTreeNodeDto mask(PersonTreeNodeDto node) {
        return mask(node, PiiVisibility.MASKED);
    }

    public PersonTreeNodeDto mask(PersonTreeNodeDto node, PiiVisibility visibility) {
        if (shouldSkipMasking(node, visibility)) {
            return node;
        }
        Set<Long> unmaskedPersonIds = resolveUnmaskedPersonIdsForCurrentUser();
        return mask(node, visibility, unmaskedPersonIds);
    }

    public PersonTreeNodeDto mask(
            PersonTreeNodeDto node, PiiVisibility visibility, Set<Long> unmaskedPersonIds) {
        if (shouldSkipMasking(node, visibility)
                || (unmaskedPersonIds != null && unmaskedPersonIds.contains(node.id()))) {
            return node;
        }
        return new PersonTreeNodeDto(
                node.id(),
                node.fullName(),
                maskDateOfBirth(node.dateOfBirth()),
                node.dateOfDeath(),
                node.placeOfBirth(),
                node.sex(),
                node.alias(),
                node.generationOffset());
    }

    private boolean shouldSkipMasking(PersonResponse response) {
        return response == null
                || response.dateOfDeath() != null
                || response.piiVisibility() == PiiVisibility.UNMASKED_TO_ALL
                || canReadFullPii();
    }

    private boolean shouldSkipMasking(PersonTreeNodeDto node, PiiVisibility visibility) {
        return node == null
                || node.dateOfDeath() != null
                || visibility == PiiVisibility.UNMASKED_TO_ALL
                || canReadFullPii();
    }

    private boolean isUnmaskedToParents(PiiVisibility visibility) {
        return visibility == PiiVisibility.UNMASKED_TO_PARENTS || visibility == PiiVisibility.UNMASKED_TO_ALL;
    }

    private Set<Long> collectRelatives(Long startPersonId, boolean upward) {
        Set<Long> discovered = new HashSet<>();
        Set<Long> visited = new HashSet<>();
        visited.add(startPersonId);
        Set<Long> frontier = Set.of(startPersonId);

        while (!frontier.isEmpty()) {
            List<Long> relatedIds = upward
                    ? parentChildRepository.findParentIdsByChildIdIn(frontier)
                    : parentChildRepository.findChildIdsByParentIdIn(frontier);
            Set<Long> nextFrontier = new HashSet<>();
            for (Long relatedId : relatedIds) {
                if (visited.add(relatedId)) {
                    discovered.add(relatedId);
                    nextFrontier.add(relatedId);
                }
            }
            frontier = nextFrontier;
        }
        return discovered;
    }

    private boolean hasAdminOrAuthority(String requiredAuthority) {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        String adminRole = UserRole.ADMIN.authority();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if (adminRole.equals(name) || requiredAuthority.equals(name)) {
                return true;
            }
        }
        return false;
    }

    private String maskDateOfBirth(String dateOfBirth) {
        if (dateOfBirth == null || dateOfBirth.length() < 4) {
            return dateOfBirth;
        }
        if (dateOfBirth.length() == 5 && dateOfBirth.endsWith("~")) {
            return dateOfBirth;
        }
        return dateOfBirth.substring(0, 4);
    }

    private String maskAddress(String address) {
        return address == null ? null : MASKED_ADDRESS;
    }
}
