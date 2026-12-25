package com.id.k3.familytree.relationship;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.TreeProperties;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.relationship.dto.FamilyTreeResponse;
import com.id.k3.familytree.relationship.dto.ParentChildEdgeDto;
import com.id.k3.familytree.relationship.dto.PartnershipEdgeDto;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds bounded multi-generation flat family graph responses centered on a root person.
 */
@RequiredArgsConstructor
@Service
public class TreeService {

    private final PersonRepository personRepository;
    private final ParentChildRelationshipRepository parentChildRepository;
    private final PartnershipRelationshipRepository partnershipRepository;
    private final RelationshipMapper relationshipMapper;
    private final TreeProperties treeProperties;
    private final PiiMaskingService piiMaskingService;
    private final PiiAuditLogger piiAuditLogger;
    private final FamilyContextService familyContextService;

    @Transactional(readOnly = true)
    public FamilyTreeResponse getFamilyTree(Long rootPersonId, Integer requestedUpDepth, Integer requestedDownDepth) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        int upDepth = resolveDepth(requestedUpDepth, treeProperties.defaultUpDepth(), "upDepth");
        int downDepth = resolveDepth(requestedDownDepth, treeProperties.defaultDownDepth(), "downDepth");

        Person root = personRepository
                .findByIdAndFamilyId(rootPersonId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + rootPersonId));

        Map<Long, Person> personsById = new LinkedHashMap<>();
        Map<Long, Integer> generationById = new LinkedHashMap<>();
        personsById.put(rootPersonId, root);
        generationById.put(rootPersonId, 0);

        expandGenerations(rootPersonId, upDepth, true, personsById, generationById);
        expandGenerations(rootPersonId, downDepth, false, personsById, generationById);
        includePartners(personsById, generationById);

        Set<Long> unmaskedPersonIds = piiMaskingService.resolveUnmaskedPersonIdsForCurrentUser();

        List<PersonTreeNodeDto> nodes = personsById.values().stream()
                .sorted(Comparator.comparingInt((Person p) -> generationById.get(p.getId()))
                        .thenComparing(Person::getId))
                .map(person -> piiMaskingService.mask(
                        relationshipMapper.toTreeNode(person, generationById.get(person.getId())),
                        person.getPiiVisibility(),
                        unmaskedPersonIds))
                .toList();

        piiAuditLogger.logTreeAccess(rootPersonId, personsById.keySet());

        List<ParentChildEdgeDto> parentChildEdges =
                parentChildRepository.findEdgesWithinPersonIds(personsById.keySet()).stream()
                        .map(relationshipMapper::toParentChildEdge)
                        .toList();

        List<PartnershipEdgeDto> partnershipEdges =
                partnershipRepository.findEdgesWithinPersonIds(personsById.keySet()).stream()
                        .map(relationshipMapper::toPartnershipEdge)
                        .toList();

        return new FamilyTreeResponse(rootPersonId, upDepth, downDepth, nodes, parentChildEdges, partnershipEdges);
    }

    private void expandGenerations(
            Long rootPersonId,
            int maxSteps,
            boolean upward,
            Map<Long, Person> personsById,
            Map<Long, Integer> generationById) {
        Set<Long> frontier = Set.of(rootPersonId);
        for (int step = 1; step <= maxSteps && !frontier.isEmpty(); step++) {
            List<ParentChildRelationship> edges = upward
                    ? parentChildRepository.findByChildIdInWithPersons(frontier)
                    : parentChildRepository.findByParentIdInWithPersons(frontier);

            Set<Long> nextFrontier = new HashSet<>();
            int generationOffset = upward ? -step : step;
            for (ParentChildRelationship edge : edges) {
                Person discovered = upward ? edge.getParent() : edge.getChild();
                if (!generationById.containsKey(discovered.getId())) {
                    personsById.put(discovered.getId(), discovered);
                    generationById.put(discovered.getId(), generationOffset);
                    nextFrontier.add(discovered.getId());
                }
            }
            frontier = nextFrontier;
        }
    }

    private void includePartners(Map<Long, Person> personsById, Map<Long, Integer> generationById) {
        Set<Long> coreIds = Set.copyOf(personsById.keySet());
        List<PartnershipRelationship> partnerships = partnershipRepository.findAllInvolvingAnyPersonId(coreIds);
        for (PartnershipRelationship partnership : partnerships) {
            Person personA = partnership.getPersonA();
            Person personB = partnership.getPersonB();
            if (coreIds.contains(personA.getId()) && !personsById.containsKey(personB.getId())) {
                personsById.put(personB.getId(), personB);
                generationById.put(personB.getId(), generationById.get(personA.getId()));
            } else if (coreIds.contains(personB.getId()) && !personsById.containsKey(personA.getId())) {
                personsById.put(personA.getId(), personA);
                generationById.put(personA.getId(), generationById.get(personB.getId()));
            }
        }
    }

    private int resolveDepth(Integer requested, int defaultValue, String paramName) {
        int resolved = requested != null ? requested : defaultValue;
        if (resolved < 0 || resolved > treeProperties.maxDepth()) {
            throw new DomainValidationException(
                    paramName + " must be between 0 and " + treeProperties.maxDepth());
        }
        return resolved;
    }
}
