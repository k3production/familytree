package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing user-defined additional person field definitions.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class AdditionalFieldService {

    private final AdditionalFieldDefinitionRepository repository;
    private final AdditionalFieldMapper mapper;

    @Transactional
    public AdditionalFieldResponse create(CreateAdditionalFieldRequest request) {
        String normalizedName = request.name().trim().toLowerCase(Locale.ROOT);
        if (repository.existsByNameIgnoreCase(normalizedName)) {
            throw new ResourceConflictException(
                    "Additional field already exists with name: " + normalizedName);
        }

        AdditionalFieldDefinition definition = new AdditionalFieldDefinition(
                normalizedName, request.displayName().trim(), request.fieldType());
        AdditionalFieldDefinition saved = repository.save(definition);

        log.info(
                "Created additional field fieldId={} name={} type={}",
                saved.getId(),
                saved.getName(),
                saved.getFieldType());
        return mapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<AdditionalFieldResponse> listAll() {
        List<AdditionalFieldDefinition> definitions = repository.findAll(Sort.by(Sort.Direction.ASC, "name"));
        return mapper.toResponseList(definitions);
    }

    @Transactional(readOnly = true)
    public AdditionalFieldResponse getById(Long id) {
        return mapper.toResponse(findByIdOrThrow(id));
    }

    @Transactional
    public AdditionalFieldResponse update(Long id, UpdateAdditionalFieldRequest request) {
        AdditionalFieldDefinition definition = findByIdOrThrow(id);
        // Key name and fieldType remain immutable so existing persisted person values stay valid.
        definition.setDisplayName(request.displayName().trim());
        AdditionalFieldDefinition saved = repository.save(definition);

        log.info("Updated additional field fieldId={}", saved.getId());
        return mapper.toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        if (!repository.existsById(id)) {
            throw new ResourceNotFoundException("Additional field not found with id: " + id);
        }
        repository.deleteById(id);
        log.info("Deleted additional field fieldId={}", id);
    }

    private AdditionalFieldDefinition findByIdOrThrow(Long id) {
        return repository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Additional field not found with id: " + id));
    }
}
