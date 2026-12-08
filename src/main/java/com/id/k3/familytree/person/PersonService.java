package com.id.k3.familytree.person;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldValue;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Application service for managing person profiles, dynamic additional fields, and searches.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class PersonService {

    private static final Set<String> STANDARD_SORT_FIELDS = Set.of("id", "fullName", "alias");
    private static final Set<String> FULL_PII_SORT_FIELDS = Set.of(
            "id", "fullName", "alias", "dateOfBirth", "dateOfDeath", "placeOfBirth", "sex", "address");

    private final PersonRepository personRepository;
    private final PersonAdditionalFieldValueRepository additionalFieldValueRepository;
    private final AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;
    private final PersonPhotoService personPhotoService;
    private final PersonMapper personMapper;
    private final PiiMaskingService piiMaskingService;
    private final PiiAuditLogger piiAuditLogger;

    @Transactional
    public PersonResponse create(CreatePersonRequest request) {
        validateLifeDates(request.dateOfBirth(), request.dateOfDeath());
        Person person = personMapper.toEntity(request);
        normalizePersonFields(person);
        Person saved = personRepository.save(person);

        List<PersonAdditionalFieldValue> savedFields =
                syncAdditionalFields(saved, request.additionalFields(), List.of());

        piiAuditLogger.logPersonAccess("CREATE", saved.getId());
        log.info("Created person personId={}", saved.getId());
        return toResponse(saved, savedFields, List.of());
    }

    @Transactional(readOnly = true)
    public PersonResponse getById(Long id) {
        Person person = findPersonOrThrow(id);
        List<PersonAdditionalFieldValue> fields =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(id);
        List<PersonPhotoResponse> photos =
                piiMaskingService.canReadPhotos() ? personPhotoService.findPhotosByPersonId(id) : List.of();
        piiAuditLogger.logPersonAccess("READ", id);
        return toResponse(person, fields, photos);
    }

    @Transactional(readOnly = true)
    public Page<PersonResponse> search(PersonSearchCriteria criteria, Pageable pageable) {
        validateSort(pageable);
        Page<Person> page = personRepository.findAll(PersonSpecifications.matchesCriteria(criteria), pageable);
        if (page.isEmpty()) {
            piiAuditLogger.logPersonBatchAccess("SEARCH", List.of());
            return page.map(person -> piiMaskingService.mask(personMapper.toResponse(person, List.of(), List.of())));
        }

        List<Long> personIds = page.getContent().stream().map(Person::getId).toList();
        piiAuditLogger.logPersonBatchAccess("SEARCH", personIds);
        Map<Long, List<PersonAdditionalFieldDto>> fieldsByPersonId = loadAdditionalFieldsByPersonIds(personIds);
        Map<Long, List<PersonPhotoResponse>> photosByPersonId = piiMaskingService.canReadPhotos()
                ? personPhotoService.findPhotosByPersonIds(personIds)
                : Map.of();

        return page.map(person -> piiMaskingService.mask(personMapper.toResponse(
                person,
                fieldsByPersonId.getOrDefault(person.getId(), List.of()),
                photosByPersonId.getOrDefault(person.getId(), List.of()))));
    }

    @Transactional(readOnly = true)
    public List<PersonResponse> getAllByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        List<Person> persons = personRepository.findAllById(ids).stream()
                .sorted(Comparator.comparing(Person::getId))
                .toList();
        if (persons.isEmpty()) {
            return List.of();
        }
        List<Long> personIds = persons.stream().map(Person::getId).toList();
        piiAuditLogger.logPersonBatchAccess("BATCH_READ", personIds);
        Map<Long, List<PersonAdditionalFieldDto>> fieldsByPersonId = loadAdditionalFieldsByPersonIds(personIds);
        Map<Long, List<PersonPhotoResponse>> photosByPersonId = piiMaskingService.canReadPhotos()
                ? personPhotoService.findPhotosByPersonIds(personIds)
                : Map.of();
        return persons.stream()
                .map(person -> piiMaskingService.mask(personMapper.toResponse(
                        person,
                        fieldsByPersonId.getOrDefault(person.getId(), List.of()),
                        photosByPersonId.getOrDefault(person.getId(), List.of()))))
                .toList();
    }

    private Map<Long, List<PersonAdditionalFieldDto>> loadAdditionalFieldsByPersonIds(List<Long> personIds) {
        return additionalFieldValueRepository
                .findByPersonIdInOrderByPersonIdAscFieldDefinitionNameAsc(personIds)
                .stream()
                .collect(Collectors.groupingBy(
                        value -> value.getPerson().getId(),
                        Collectors.mapping(personMapper::toAdditionalFieldDto, Collectors.toList())));
    }

    @Transactional
    public PersonResponse update(Long id, UpdatePersonRequest request) {
        validateLifeDates(request.dateOfBirth(), request.dateOfDeath());
        Person person = findPersonOrThrow(id);
        enforcePiiWriteAuthorization(person, request);
        personMapper.updateEntity(request, person);
        normalizePersonFields(person);
        Person saved = personRepository.save(person);

        List<PersonAdditionalFieldValue> existing =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(id);
        List<PersonAdditionalFieldValue> synced =
                syncAdditionalFields(saved, request.additionalFields(), existing);
        List<PersonPhotoResponse> photos =
                piiMaskingService.canReadPhotos() ? personPhotoService.findPhotosByPersonId(id) : List.of();

        piiAuditLogger.logPersonAccess("UPDATE", saved.getId());
        log.info("Updated person personId={}", saved.getId());
        return toResponse(saved, synced, photos);
    }

    @Transactional
    public void delete(Long id) {
        if (!personRepository.existsById(id)) {
            throw new ResourceNotFoundException("Person not found with id: " + id);
        }
        personPhotoService.scheduleCleanupForPerson(id);
        personRepository.deleteById(id);
        piiAuditLogger.logPersonAccess("DELETE", id);
        log.info("Deleted person personId={}", id);
    }

    private Person findPersonOrThrow(Long id) {
        return personRepository
                .findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + id));
    }

    private PersonResponse toResponse(
            Person person, List<PersonAdditionalFieldValue> values, List<PersonPhotoResponse> photos) {
        List<PersonAdditionalFieldDto> fieldDtos = values.stream()
                .sorted(Comparator.comparing(value -> value.getFieldDefinition().getName()))
                .map(personMapper::toAdditionalFieldDto)
                .toList();
        return piiMaskingService.mask(personMapper.toResponse(person, fieldDtos, photos));
    }

    private void validateLifeDates(LocalDate dateOfBirth, LocalDate dateOfDeath) {
        if (dateOfBirth != null && dateOfDeath != null && dateOfDeath.isBefore(dateOfBirth)) {
            throw new DomainValidationException("dateOfDeath must not be before dateOfBirth");
        }
    }

    private void enforcePiiWriteAuthorization(Person existing, UpdatePersonRequest request) {
        String normalizedRequestedAddress = trimToNull(request.address());
        boolean dobChanged = !Objects.equals(existing.getDateOfBirth(), request.dateOfBirth());
        boolean addressChanged = !Objects.equals(existing.getAddress(), normalizedRequestedAddress);
        if ((dobChanged || addressChanged) && !piiMaskingService.canWriteFullPii()) {
            throw new AccessDeniedException(
                    "Updating person PII fields (dateOfBirth, address) requires ACCESS_PERSON_PII_WRITE authority");
        }
    }

    private void validateSort(Pageable pageable) {
        if (pageable == null || pageable.getSort().isUnsorted()) {
            return;
        }
        Set<String> allowedFields = piiMaskingService.canReadFullPii() ? FULL_PII_SORT_FIELDS : STANDARD_SORT_FIELDS;
        for (Sort.Order order : pageable.getSort()) {
            if (!allowedFields.contains(order.getProperty())) {
                throw new DomainValidationException("Sorting by field '" + order.getProperty() + "' is not allowed");
            }
        }
    }

    private void normalizePersonFields(Person person) {
        if (person.getFullName() != null) {
            person.setFullName(person.getFullName().trim());
        }
        if (person.getPlaceOfBirth() != null) {
            person.setPlaceOfBirth(person.getPlaceOfBirth().trim());
        }
        person.setAlias(trimToNull(person.getAlias()));
        person.setAddress(trimToNull(person.getAddress()));
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private List<PersonAdditionalFieldValue> syncAdditionalFields(
            Person person,
            Map<String, String> requestedFields,
            List<PersonAdditionalFieldValue> existingValues) {
        Map<AdditionalFieldDefinition, String> resolved = resolveAdditionalFields(requestedFields);

        Map<Long, PersonAdditionalFieldValue> existingByDefId = existingValues.stream()
                .collect(Collectors.toMap(
                        value -> value.getFieldDefinition().getId(), Function.identity()));

        Map<Long, AdditionalFieldDefinition> targetDefsById = resolved.keySet().stream()
                .collect(Collectors.toMap(AdditionalFieldDefinition::getId, Function.identity()));

        List<PersonAdditionalFieldValue> toDelete = existingValues.stream()
                .filter(existing -> !targetDefsById.containsKey(existing.getFieldDefinition().getId()))
                .toList();
        if (!toDelete.isEmpty()) {
            additionalFieldValueRepository.deleteAllInBatch(toDelete);
        }

        if (resolved.isEmpty()) {
            return List.of();
        }

        List<PersonAdditionalFieldValue> toSave = new ArrayList<>();
        for (Map.Entry<AdditionalFieldDefinition, String> entry : resolved.entrySet()) {
            AdditionalFieldDefinition definition = entry.getKey();
            String canonicalValue = entry.getValue();
            PersonAdditionalFieldValue existing = existingByDefId.get(definition.getId());
            if (existing != null) {
                existing.setStringValue(canonicalValue);
                toSave.add(existing);
            } else {
                toSave.add(new PersonAdditionalFieldValue(person, definition, canonicalValue));
            }
        }
        return additionalFieldValueRepository.saveAll(toSave);
    }

    private Map<AdditionalFieldDefinition, String> resolveAdditionalFields(Map<String, String> requestedFields) {
        if (requestedFields == null || requestedFields.isEmpty()) {
            return Map.of();
        }

        Map<String, String> normalizedInput = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : requestedFields.entrySet()) {
            String rawKey = entry.getKey();
            if (rawKey == null || rawKey.isBlank()) {
                throw new DomainValidationException("Additional field name must not be blank");
            }
            String normalizedKey = rawKey.trim().toLowerCase(Locale.ROOT);
            if (normalizedInput.containsKey(normalizedKey)) {
                throw new DomainValidationException("Duplicate additional field name: '" + normalizedKey + "'");
            }
            normalizedInput.put(normalizedKey, entry.getValue());
        }

        List<AdditionalFieldDefinition> definitions =
                additionalFieldDefinitionRepository.findByNameInIgnoreCase(normalizedInput.keySet());
        Map<String, AdditionalFieldDefinition> definitionsByName = definitions.stream()
                .collect(Collectors.toMap(
                        def -> def.getName().toLowerCase(Locale.ROOT), Function.identity()));

        List<String> unknownFields = normalizedInput.keySet().stream()
                .filter(key -> !definitionsByName.containsKey(key))
                .toList();
        if (!unknownFields.isEmpty()) {
            throw new DomainValidationException(
                    "Unknown additional field(s): " + String.join(", ", unknownFields));
        }

        Map<AdditionalFieldDefinition, String> resolved = new LinkedHashMap<>();
        for (Map.Entry<String, String> entry : normalizedInput.entrySet()) {
            AdditionalFieldDefinition definition = definitionsByName.get(entry.getKey());
            AdditionalFieldValue typedValue =
                    AdditionalFieldValue.parse(definition.getFieldType(), definition.getName(), entry.getValue());
            resolved.put(definition, typedValue.toDatabaseString());
        }
        return resolved;
    }
}
