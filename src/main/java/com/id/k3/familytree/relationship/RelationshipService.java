package com.id.k3.familytree.relationship;

import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.ChangeRequestType;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonService;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.ParentChildResponse;
import com.id.k3.familytree.relationship.dto.PartnershipResponse;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import com.id.k3.familytree.security.FamilyContextService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing parent-child and partnership relationships.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class RelationshipService {

    private final ParentChildRelationshipRepository parentChildRepository;
    private final PartnershipRelationshipRepository partnershipRepository;
    private final PersonRepository personRepository;
    private final PersonService personService;
    private final RelationshipMapper relationshipMapper;
    private final FamilyContextService familyContextService;
    private final ApprovalPolicyService approvalPolicyService;
    private final ChangeRequestSubmissionService changeRequestSubmissionService;

    @Transactional
    public MutationOutcome<ParentChildResponse> createParentChild(CreateParentChildRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (Objects.equals(request.parentId(), request.childId())) {
            throw new DomainValidationException("A person cannot be their own parent");
        }

        Person parent = findPersonOrThrow(request.parentId(), familyId);
        Person child = findPersonOrThrow(request.childId(), familyId);

        if (parentChildRepository.existsByParentIdAndChildId(parent.getId(), child.getId())) {
            throw new ResourceConflictException("Parent-child relationship already exists");
        }

        ensureNoAncestorCycle(parent.getId(), child.getId());

        if (approvalPolicyService.requiresApprovalForParentChildCreate(parent, child)) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PARENT_CHILD_CREATE,
                    parent.getId(),
                    child.getId(),
                    null,
                    request));
        }

        return MutationOutcome.applied(saveParentChild(parent, child, familyId));
    }

    @Transactional
    public ParentChildResponse applyCreateParentChild(CreateParentChildRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (Objects.equals(request.parentId(), request.childId())) {
            throw new DomainValidationException("A person cannot be their own parent");
        }

        Person parent = findPersonOrThrow(request.parentId(), familyId);
        Person child = findPersonOrThrow(request.childId(), familyId);

        if (parentChildRepository.existsByParentIdAndChildId(parent.getId(), child.getId())) {
            throw new ResourceConflictException("Parent-child relationship already exists");
        }

        ensureNoAncestorCycle(parent.getId(), child.getId());
        return saveParentChild(parent, child, familyId);
    }

    private ParentChildResponse saveParentChild(Person parent, Person child, Long familyId) {
        ParentChildRelationship saved =
                parentChildRepository.save(new ParentChildRelationship(parent, child));
        log.info(
                "Created parent-child relationshipId={} parentId={} childId={} familyId={}",
                saved.getId(),
                parent.getId(),
                child.getId(),
                familyId);
        return relationshipMapper.toParentChildResponse(saved);
    }

    @Transactional
    public MutationOutcome<Void> deleteParentChild(Long relationshipId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ParentChildRelationship relationship = parentChildRepository
                .findByIdAndParentFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Parent-child relationship not found with id: " + relationshipId));
        if (approvalPolicyService.requiresApprovalForRelationshipMutation(
                relationship.getParent().getId(), relationship.getChild().getId())) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PARENT_CHILD_DELETE,
                    relationship.getParent().getId(),
                    relationship.getChild().getId(),
                    relationshipId,
                    null));
        }
        parentChildRepository.delete(relationship);
        log.info("Deleted parent-child relationshipId={} familyId={}", relationshipId, familyId);
        return MutationOutcome.appliedVoid();
    }

    @Transactional
    public void applyDeleteParentChild(Long relationshipId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ParentChildRelationship relationship = parentChildRepository
                .findByIdAndParentFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Parent-child relationship not found with id: " + relationshipId));
        parentChildRepository.delete(relationship);
        log.info("Deleted parent-child relationshipId={} familyId={}", relationshipId, familyId);
    }

    @Transactional(readOnly = true)
    public List<ParentChildResponse> getParents(Long personId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ensurePersonExists(personId, familyId);
        return parentChildRepository.findByChildIdWithPersons(personId).stream()
                .map(relationshipMapper::toParentChildResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParentChildResponse> getChildren(Long personId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ensurePersonExists(personId, familyId);
        return parentChildRepository.findByParentIdWithPersons(personId).stream()
                .map(relationshipMapper::toParentChildResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PersonResponse> getSiblings(Long personId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ensurePersonExists(personId, familyId);
        List<Long> parentIds = parentChildRepository.findParentIdsByChildIdIn(List.of(personId));
        if (parentIds.isEmpty()) {
            return List.of();
        }
        List<Long> siblingIds = parentChildRepository.findSiblingIds(parentIds, personId);
        return personService.getAllByIds(siblingIds);
    }

    @Transactional
    public MutationOutcome<PartnershipResponse> createPartnership(CreatePartnershipRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (Objects.equals(request.personAId(), request.personBId())) {
            throw new DomainValidationException("A person cannot form a partnership with themselves");
        }
        validateDateRange(request.startDate(), request.endDate());

        Person p1 = findPersonOrThrow(request.personAId(), familyId);
        Person p2 = findPersonOrThrow(request.personBId(), familyId);

        // Store canonical personA.id < personB.id ordering so unordered pairs stay unique.
        Person first = p1.getId() < p2.getId() ? p1 : p2;
        Person second = p1.getId() < p2.getId() ? p2 : p1;

        if (partnershipRepository.existsByPersonAIdAndPersonBId(first.getId(), second.getId())) {
            throw new ResourceConflictException("Partnership relationship already exists between these persons");
        }

        if (approvalPolicyService.requiresApprovalForPartnershipCreate(first, second)) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PARTNERSHIP_CREATE,
                    first.getId(),
                    second.getId(),
                    null,
                    request));
        }

        return MutationOutcome.applied(savePartnership(first, second, request, familyId));
    }

    @Transactional
    public PartnershipResponse applyCreatePartnership(CreatePartnershipRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (Objects.equals(request.personAId(), request.personBId())) {
            throw new DomainValidationException("A person cannot form a partnership with themselves");
        }
        validateDateRange(request.startDate(), request.endDate());

        Person p1 = findPersonOrThrow(request.personAId(), familyId);
        Person p2 = findPersonOrThrow(request.personBId(), familyId);

        Person first = p1.getId() < p2.getId() ? p1 : p2;
        Person second = p1.getId() < p2.getId() ? p2 : p1;

        if (partnershipRepository.existsByPersonAIdAndPersonBId(first.getId(), second.getId())) {
            throw new ResourceConflictException("Partnership relationship already exists between these persons");
        }

        return savePartnership(first, second, request, familyId);
    }

    private PartnershipResponse savePartnership(
            Person first, Person second, CreatePartnershipRequest request, Long familyId) {
        PartnershipRelationship saved = partnershipRepository.save(new PartnershipRelationship(
                first, second, request.status(), request.startDate(), request.endDate()));
        log.info(
                "Created partnership relationshipId={} personAId={} personBId={} status={} familyId={}",
                saved.getId(),
                first.getId(),
                second.getId(),
                saved.getStatus(),
                familyId);
        return relationshipMapper.toPartnershipResponse(saved);
    }

    @Transactional
    public MutationOutcome<PartnershipResponse> updatePartnership(
            Long relationshipId, UpdatePartnershipRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateDateRange(request.startDate(), request.endDate());
        PartnershipRelationship partnership = partnershipRepository
                .findByIdAndPersonAFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Partnership relationship not found with id: " + relationshipId));

        if (approvalPolicyService.requiresApprovalForRelationshipMutation(
                partnership.getPersonA().getId(), partnership.getPersonB().getId())) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PARTNERSHIP_UPDATE,
                    partnership.getPersonA().getId(),
                    partnership.getPersonB().getId(),
                    relationshipId,
                    request));
        }

        return MutationOutcome.applied(saveUpdatedPartnership(partnership, request, familyId));
    }

    @Transactional
    public PartnershipResponse applyUpdatePartnership(Long relationshipId, UpdatePartnershipRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateDateRange(request.startDate(), request.endDate());
        PartnershipRelationship partnership = partnershipRepository
                .findByIdAndPersonAFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Partnership relationship not found with id: " + relationshipId));
        return saveUpdatedPartnership(partnership, request, familyId);
    }

    private PartnershipResponse saveUpdatedPartnership(
            PartnershipRelationship partnership, UpdatePartnershipRequest request, Long familyId) {
        partnership.setStatus(request.status());
        partnership.setStartDate(request.startDate());
        partnership.setEndDate(request.endDate());
        PartnershipRelationship saved = partnershipRepository.save(partnership);

        log.info(
                "Updated partnership relationshipId={} status={} familyId={}",
                saved.getId(),
                saved.getStatus(),
                familyId);
        return relationshipMapper.toPartnershipResponse(saved);
    }

    @Transactional
    public MutationOutcome<Void> deletePartnership(Long relationshipId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        PartnershipRelationship partnership = partnershipRepository
                .findByIdAndPersonAFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Partnership relationship not found with id: " + relationshipId));
        if (approvalPolicyService.requiresApprovalForRelationshipMutation(
                partnership.getPersonA().getId(), partnership.getPersonB().getId())) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PARTNERSHIP_DELETE,
                    partnership.getPersonA().getId(),
                    partnership.getPersonB().getId(),
                    relationshipId,
                    null));
        }
        partnershipRepository.delete(partnership);
        log.info("Deleted partnership relationshipId={} familyId={}", relationshipId, familyId);
        return MutationOutcome.appliedVoid();
    }

    @Transactional
    public void applyDeletePartnership(Long relationshipId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        PartnershipRelationship partnership = partnershipRepository
                .findByIdAndPersonAFamilyId(relationshipId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Partnership relationship not found with id: " + relationshipId));
        partnershipRepository.delete(partnership);
        log.info("Deleted partnership relationshipId={} familyId={}", relationshipId, familyId);
    }

    @Transactional(readOnly = true)
    public List<PartnershipResponse> getPartnerships(Long personId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        ensurePersonExists(personId, familyId);
        return partnershipRepository.findAllByPersonIdWithPersons(personId).stream()
                .map(relationshipMapper::toPartnershipResponse)
                .toList();
    }

    private void ensureNoAncestorCycle(Long parentId, Long childId) {
        Set<Long> visited = new HashSet<>(List.of(parentId));
        List<Long> frontier = List.of(parentId);
        while (!frontier.isEmpty()) {
            List<Long> ancestorIds = parentChildRepository.findParentIdsByChildIdIn(frontier);
            List<Long> nextFrontier = new ArrayList<>();
            for (Long ancestorId : ancestorIds) {
                if (Objects.equals(ancestorId, childId)) {
                    throw new DomainValidationException(
                            "Adding parent-child relationship would create an ancestor cycle");
                }
                if (visited.add(ancestorId)) {
                    nextFrontier.add(ancestorId);
                }
            }
            frontier = nextFrontier;
        }
    }

    private void validateDateRange(LocalDate startDate, LocalDate endDate) {
        if (startDate != null && endDate != null && startDate.isAfter(endDate)) {
            throw new DomainValidationException("startDate must not be after endDate");
        }
    }

    private Person findPersonOrThrow(Long id, Long familyId) {
        return personRepository
                .findByIdAndFamilyId(id, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + id));
    }

    private void ensurePersonExists(Long id, Long familyId) {
        if (!personRepository.existsByIdAndFamilyId(id, familyId)) {
            throw new ResourceNotFoundException("Person not found with id: " + id);
        }
    }
}
