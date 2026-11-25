package com.id.k3.familytree.relationship;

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

    @Transactional
    public ParentChildResponse createParentChild(CreateParentChildRequest request) {
        if (Objects.equals(request.parentId(), request.childId())) {
            throw new DomainValidationException("A person cannot be their own parent");
        }

        Person parent = findPersonOrThrow(request.parentId());
        Person child = findPersonOrThrow(request.childId());

        if (parentChildRepository.existsByParentIdAndChildId(parent.getId(), child.getId())) {
            throw new ResourceConflictException("Parent-child relationship already exists");
        }

        ensureNoAncestorCycle(parent.getId(), child.getId());

        ParentChildRelationship saved =
                parentChildRepository.save(new ParentChildRelationship(parent, child));
        log.info(
                "Created parent-child relationshipId={} parentId={} childId={}",
                saved.getId(),
                parent.getId(),
                child.getId());
        return relationshipMapper.toParentChildResponse(saved);
    }

    @Transactional
    public void deleteParentChild(Long relationshipId) {
        if (!parentChildRepository.existsById(relationshipId)) {
            throw new ResourceNotFoundException("Parent-child relationship not found with id: " + relationshipId);
        }
        parentChildRepository.deleteById(relationshipId);
        log.info("Deleted parent-child relationshipId={}", relationshipId);
    }

    @Transactional(readOnly = true)
    public List<ParentChildResponse> getParents(Long personId) {
        ensurePersonExists(personId);
        return parentChildRepository.findByChildIdWithPersons(personId).stream()
                .map(relationshipMapper::toParentChildResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ParentChildResponse> getChildren(Long personId) {
        ensurePersonExists(personId);
        return parentChildRepository.findByParentIdWithPersons(personId).stream()
                .map(relationshipMapper::toParentChildResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<PersonResponse> getSiblings(Long personId) {
        ensurePersonExists(personId);
        List<Long> parentIds = parentChildRepository.findParentIdsByChildIdIn(List.of(personId));
        if (parentIds.isEmpty()) {
            return List.of();
        }
        List<Long> siblingIds = parentChildRepository.findSiblingIds(parentIds, personId);
        return personService.getAllByIds(siblingIds);
    }

    @Transactional
    public PartnershipResponse createPartnership(CreatePartnershipRequest request) {
        if (Objects.equals(request.personAId(), request.personBId())) {
            throw new DomainValidationException("A person cannot form a partnership with themselves");
        }
        validateDateRange(request.startDate(), request.endDate());

        Person p1 = findPersonOrThrow(request.personAId());
        Person p2 = findPersonOrThrow(request.personBId());

        // Store canonical personA.id < personB.id ordering so unordered pairs stay unique.
        Person first = p1.getId() < p2.getId() ? p1 : p2;
        Person second = p1.getId() < p2.getId() ? p2 : p1;

        if (partnershipRepository.existsByPersonAIdAndPersonBId(first.getId(), second.getId())) {
            throw new ResourceConflictException("Partnership relationship already exists between these persons");
        }

        PartnershipRelationship saved = partnershipRepository.save(new PartnershipRelationship(
                first, second, request.status(), request.startDate(), request.endDate()));
        log.info(
                "Created partnership relationshipId={} personAId={} personBId={} status={}",
                saved.getId(),
                first.getId(),
                second.getId(),
                saved.getStatus());
        return relationshipMapper.toPartnershipResponse(saved);
    }

    @Transactional
    public PartnershipResponse updatePartnership(Long relationshipId, UpdatePartnershipRequest request) {
        validateDateRange(request.startDate(), request.endDate());
        PartnershipRelationship partnership = partnershipRepository
                .findById(relationshipId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Partnership relationship not found with id: " + relationshipId));

        partnership.setStatus(request.status());
        partnership.setStartDate(request.startDate());
        partnership.setEndDate(request.endDate());
        PartnershipRelationship saved = partnershipRepository.save(partnership);

        log.info("Updated partnership relationshipId={} status={}", saved.getId(), saved.getStatus());
        return relationshipMapper.toPartnershipResponse(saved);
    }

    @Transactional
    public void deletePartnership(Long relationshipId) {
        if (!partnershipRepository.existsById(relationshipId)) {
            throw new ResourceNotFoundException(
                    "Partnership relationship not found with id: " + relationshipId);
        }
        partnershipRepository.deleteById(relationshipId);
        log.info("Deleted partnership relationshipId={}", relationshipId);
    }

    @Transactional(readOnly = true)
    public List<PartnershipResponse> getPartnerships(Long personId) {
        ensurePersonExists(personId);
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

    private Person findPersonOrThrow(Long id) {
        return personRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + id));
    }

    private void ensurePersonExists(Long id) {
        if (!personRepository.existsById(id)) {
            throw new ResourceNotFoundException("Person not found with id: " + id);
        }
    }
}
