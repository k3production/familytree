package com.id.k3.familytree.approval;

import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * Evaluates whether a family-scoped write operation requires administrator approval.
 * <p>
 * Global {@code ADMIN} and {@code FAMILY_ADMIN} users bypass approval. Regular {@code USER} accounts
 * may directly mutate themselves, their direct descendants, and brand-new unlinked persons they created;
 * mutating or linking existing persons outside that boundary requires admin approval.
 */
@RequiredArgsConstructor
@Service
public class ApprovalPolicyService {

    private final FamilyContextService familyContextService;
    private final ParentChildRelationshipRepository parentChildRepository;
    private final PartnershipRelationshipRepository partnershipRepository;

    public boolean isAdmin() {
        return familyContextService.isGlobalAdmin() || familyContextService.isFamilyAdmin();
    }

    public boolean requiresApprovalForPersonMutation(Person target) {
        if (isAdmin()) {
            return false;
        }
        Set<Long> allowed = resolveSelfAndDirectDescendantIds();
        if (allowed.contains(target.getId())) {
            return false;
        }
        return !isNewlyCreatedUnlinkedByCurrentUser(target);
    }

    public boolean requiresApprovalForParentChildCreate(Person parent, Person child) {
        if (isAdmin()) {
            return false;
        }
        Set<Long> allowed = resolveSelfAndDirectDescendantIds();
        if (!allowed.contains(parent.getId())) {
            return true;
        }
        if (allowed.contains(child.getId())) {
            return false;
        }
        return !isNewlyCreatedUnlinkedByCurrentUser(child);
    }

    public boolean requiresApprovalForPartnershipCreate(Person personA, Person personB) {
        if (isAdmin()) {
            return false;
        }
        Set<Long> allowed = resolveSelfAndDirectDescendantIds();
        boolean aAllowed = allowed.contains(personA.getId());
        boolean bAllowed = allowed.contains(personB.getId());
        if (aAllowed && bAllowed) {
            return false;
        }
        if (aAllowed && isNewlyCreatedUnlinkedByCurrentUser(personB)) {
            return false;
        }
        if (bAllowed && isNewlyCreatedUnlinkedByCurrentUser(personA)) {
            return false;
        }
        return true;
    }

    public boolean requiresApprovalForRelationshipMutation(Long personAId, Long personBId) {
        if (isAdmin()) {
            return false;
        }
        Set<Long> allowed = resolveSelfAndDirectDescendantIds();
        return !(allowed.contains(personAId) && allowed.contains(personBId));
    }

    public Set<Long> resolveSelfAndDirectDescendantIds() {
        Optional<Long> callerPersonIdOpt =
                familyContextService.getCurrentUserDetails().map(AppUserDetails::getPersonId);
        if (callerPersonIdOpt.isEmpty()) {
            return Set.of();
        }
        Long callerPersonId = callerPersonIdOpt.get();
        Set<Long> allowed = new HashSet<>();
        allowed.add(callerPersonId);

        Set<Long> frontier = Set.of(callerPersonId);
        while (!frontier.isEmpty()) {
            List<Long> childIds = parentChildRepository.findChildIdsByParentIdIn(frontier);
            Set<Long> nextFrontier = new HashSet<>();
            for (Long childId : childIds) {
                if (allowed.add(childId)) {
                    nextFrontier.add(childId);
                }
            }
            frontier = nextFrontier;
        }
        return Collections.unmodifiableSet(allowed);
    }

    private boolean isNewlyCreatedUnlinkedByCurrentUser(Person person) {
        Optional<Long> currentUserId =
                familyContextService.getCurrentUserDetails().map(AppUserDetails::getId);
        if (currentUserId.isEmpty() || !Objects.equals(person.getCreatedByUserId(), currentUserId.get())) {
            return false;
        }
        Long personId = person.getId();
        return !parentChildRepository.existsByParentIdOrChildId(personId, personId)
                && !partnershipRepository.existsByPersonAIdOrPersonBId(personId, personId);
    }
}
