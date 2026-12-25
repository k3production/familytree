package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.security.FamilyContextService;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing global and family-scoped additional person field definitions.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AdditionalFieldService {

    private final AdditionalFieldDefinitionRepository repository;
    private final AdditionalFieldMapper mapper;
    private final FamilyContextService familyContextService;

    @Transactional
    public AdditionalFieldResponse create(CreateAdditionalFieldRequest request) {
        String normalizedName = request.name().trim().toLowerCase(Locale.ROOT);
        AdditionalFieldScope targetScope = resolveCreateScope(request.scope());

        Long targetFamilyId;
        if (targetScope == AdditionalFieldScope.GLOBAL) {
            if (!familyContextService.isGlobalAdmin()) {
                throw new AccessDeniedException(
                        "Only global ADMIN users can create GLOBAL additional field definitions");
            }
            if (repository.existsByNameIgnoreCase(normalizedName)) {
                throw new ResourceConflictException(
                        "Additional field already exists with name: " + normalizedName);
            }
            targetFamilyId = null;
        } else {
            targetFamilyId = familyContextService.requireCurrentFamilyId();
            if (repository.existsByNameIgnoreCaseAndFamilyIdIsNull(normalizedName)
                    || repository.existsByNameIgnoreCaseAndFamilyId(normalizedName, targetFamilyId)) {
                throw new ResourceConflictException(
                        "Additional field already exists with name: " + normalizedName);
            }
        }

        AdditionalFieldDefinition definition = new AdditionalFieldDefinition(
                normalizedName,
                request.displayName().trim(),
                request.fieldType(),
                request.sensitiveOrDefault(),
                targetScope,
                targetFamilyId);
        AdditionalFieldDefinition saved = repository.save(definition);

        log.info(
                "Created additional field fieldId={} name={} type={} sensitive={} scope={} familyId={}",
                saved.getId(),
                saved.getName(),
                saved.getFieldType(),
                saved.isSensitive(),
                saved.getScope(),
                saved.getFamilyId());
        return mapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdditionalFieldResponse> listAll() {
        Optional<Long> currentFamilyId = familyContextService.getCurrentFamilyId();
        List<AdditionalFieldDefinition> definitions;
        if (familyContextService.isGlobalAdmin() && currentFamilyId.isEmpty()) {
            definitions = repository.findByFamilyIdIsNullOrderByNameAsc();
        } else {
            Long familyId = familyContextService.requireCurrentFamilyId();
            definitions = repository.findVisibleForFamily(familyId);
        }
        return mapper.toResponseList(definitions);
    }

    @Transactional(readOnly = true)
    public AdditionalFieldResponse getById(Long id) {
        return mapper.toResponse(findAccessibleOrThrow(id));
    }

    @Transactional
    public AdditionalFieldResponse update(Long id, UpdateAdditionalFieldRequest request) {
        AdditionalFieldDefinition definition = findAccessibleOrThrow(id);
        ensureCanMutate(definition);

        // Key name, fieldType, and scope remain immutable so existing persisted person values stay valid.
        definition.setDisplayName(request.displayName().trim());
        if (request.sensitive() != null) {
            definition.setSensitive(request.sensitive());
        }
        AdditionalFieldDefinition saved = repository.save(definition);

        log.info(
                "Updated additional field fieldId={} scope={} familyId={}",
                saved.getId(),
                saved.getScope(),
                saved.getFamilyId());
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        AdditionalFieldDefinition definition = findAccessibleOrThrow(id);
        ensureCanMutate(definition);

        repository.delete(definition);
        log.info(
                "Deleted additional field fieldId={} scope={} familyId={}",
                id,
                definition.getScope(),
                definition.getFamilyId());
    }

    private AdditionalFieldScope resolveCreateScope(AdditionalFieldScope requestedScope) {
        if (requestedScope != null) {
            return requestedScope;
        }
        if (familyContextService.isGlobalAdmin()) {
            return familyContextService.getCurrentFamilyId().isPresent()
                    ? AdditionalFieldScope.FAMILY
                    : AdditionalFieldScope.GLOBAL;
        }
        return AdditionalFieldScope.FAMILY;
    }

    private AdditionalFieldDefinition findAccessibleOrThrow(Long id) {
        if (familyContextService.isGlobalAdmin()
                && familyContextService.getCurrentFamilyId().isEmpty()) {
            return repository
                    .findById(id)
                    .orElseThrow(() -> new ResourceNotFoundException("Additional field not found with id: " + id));
        }
        Long familyId = familyContextService.requireCurrentFamilyId();
        return repository
                .findByIdVisibleForFamily(id, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Additional field not found with id: " + id));
    }

    private void ensureCanMutate(AdditionalFieldDefinition definition) {
        if (definition.getScope() == AdditionalFieldScope.GLOBAL && !familyContextService.isGlobalAdmin()) {
            throw new AccessDeniedException(
                    "Only global ADMIN users can modify or delete GLOBAL additional field definitions");
        }
    }
}
