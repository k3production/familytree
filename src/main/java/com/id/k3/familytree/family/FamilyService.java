package com.id.k3.familytree.family;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.approval.ChangeRequestRepository;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.dto.CreateFamilyRequest;
import com.id.k3.familytree.family.dto.FamilyResetResponse;
import com.id.k3.familytree.family.dto.FamilyResponse;
import com.id.k3.familytree.family.dto.UpdateFamilyRequest;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.photo.PersonPhotoRepository;
import com.id.k3.familytree.photo.PhotoFilesDeletedEvent;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing {@link Family} tenants.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class FamilyService {

    private final FamilyRepository familyRepository;
    private final PersonRepository personRepository;
    private final PersonAdditionalFieldValueRepository personAdditionalFieldValueRepository;
    private final PersonPhotoRepository personPhotoRepository;
    private final ParentChildRelationshipRepository parentChildRelationshipRepository;
    private final PartnershipRelationshipRepository partnershipRelationshipRepository;
    private final FamilyMembershipRepository membershipRepository;
    private final AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;
    private final ChangeRequestRepository changeRequestRepository;
    private final FamilyMapper familyMapper;
    private final FamilyContextService familyContextService;
    private final ApplicationEventPublisher eventPublisher;
    private final PiiAuditLogger piiAuditLogger;

    @Transactional
    public FamilyResponse create(CreateFamilyRequest request) {
        String normalizedName = request.name().trim();
        if (familyRepository.existsByNameIgnoreCase(normalizedName)) {
            throw new ResourceConflictException("Family already exists with name: " + normalizedName);
        }

        Family saved = familyRepository.save(new Family(normalizedName, trimToNull(request.description())));
        log.info("Created family familyId={} name={}", saved.getId(), saved.getName());
        return familyMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public Page<FamilyResponse> list(Pageable pageable) {
        if (familyContextService.isGlobalAdmin()) {
            return familyRepository.findAll(pageable).map(familyMapper::toResponse);
        }
        Long currentFamilyId = familyContextService.requireCurrentFamilyId();
        return familyRepository.findById(currentFamilyId, pageable).map(familyMapper::toResponse);
    }

    @Transactional(readOnly = true)
    public FamilyResponse getById(Long id) {
        ensureCanAccessFamily(id);
        return familyMapper.toResponse(findOrThrow(id));
    }

    @Transactional
    public FamilyResponse update(Long id, UpdateFamilyRequest request) {
        ensureCanAccessFamily(id);
        Family family = findOrThrow(id);

        String normalizedName = request.name().trim();
        if (familyRepository.existsByNameIgnoreCaseAndIdNot(normalizedName, id)) {
            throw new ResourceConflictException("Family already exists with name: " + normalizedName);
        }

        family.setName(normalizedName);
        family.setDescription(trimToNull(request.description()));
        Family saved = familyRepository.save(family);
        log.info("Updated family familyId={} name={}", saved.getId(), saved.getName());
        return familyMapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Family family = findOrThrow(id);
        if (personRepository.existsByFamilyId(id)
                || membershipRepository.existsByFamilyId(id)
                || additionalFieldDefinitionRepository.existsByFamilyId(id)
                || changeRequestRepository.existsByFamilyId(id)) {
            throw new DomainValidationException(
                    "Cannot delete family with existing persons, users, family-scoped additional fields, or change requests");
        }
        familyRepository.delete(family);
        log.info("Deleted family familyId={}", id);
    }

    @Transactional
    public FamilyResetResponse resetFamilyData(Long familyId) {
        ensureCanAccessFamily(familyId);
        findOrThrow(familyId);

        List<String> photoKeys = new ArrayList<>(personPhotoRepository.findStorageKeysByFamilyId(familyId));
        photoKeys.addAll(changeRequestRepository.findStagedPhotoStorageKeysByFamilyId(familyId));

        int changeRequestsDeleted = changeRequestRepository.deleteByFamilyId(familyId);
        int photosDeleted = personPhotoRepository.deleteByFamilyId(familyId);
        int parentChildDeleted = parentChildRelationshipRepository.deleteByFamilyId(familyId);
        int partnershipsDeleted = partnershipRelationshipRepository.deleteByFamilyId(familyId);
        personAdditionalFieldValueRepository.deleteByFamilyId(familyId);
        int membershipsUnlinked = membershipRepository.unlinkPersonsByFamilyId(familyId);
        int personsDeleted = personRepository.deleteByFamilyId(familyId);
        int definitionsDeleted = additionalFieldDefinitionRepository.deleteByFamilyId(familyId);

        if (!photoKeys.isEmpty()) {
            eventPublisher.publishEvent(new PhotoFilesDeletedEvent(photoKeys));
        }

        piiAuditLogger.logFamilyReset(familyId, personsDeleted, membershipsUnlinked);
        log.info(
                "Reset family data familyId={} personsDeleted={} parentChildDeleted={} partnershipsDeleted={} definitionsDeleted={} photosDeleted={} changeRequestsDeleted={} membershipsUnlinked={}",
                familyId,
                personsDeleted,
                parentChildDeleted,
                partnershipsDeleted,
                definitionsDeleted,
                photosDeleted,
                changeRequestsDeleted,
                membershipsUnlinked);

        return new FamilyResetResponse(
                familyId,
                personsDeleted,
                parentChildDeleted,
                partnershipsDeleted,
                definitionsDeleted,
                photosDeleted,
                changeRequestsDeleted,
                membershipsUnlinked);
    }

    private void ensureCanAccessFamily(Long targetFamilyId) {
        if (familyContextService.isGlobalAdmin()) {
            return;
        }
        Long currentFamilyId = familyContextService.requireCurrentFamilyId();
        if (!Objects.equals(currentFamilyId, targetFamilyId)) {
            throw new ResourceNotFoundException("Family not found with id: " + targetFamilyId);
        }
    }

    private Family findOrThrow(Long id) {
        return familyRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Family not found with id: " + id));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
