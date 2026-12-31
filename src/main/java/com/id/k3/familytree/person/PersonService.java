package com.id.k3.familytree.person;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldValue;
import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.ChangeRequestType;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdateOwnPrivacyRequest;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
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

    private static final String DATE_OF_BIRTH_FIELD = "Date of birth";
    private static final String DATE_OF_DEATH_FIELD = "Date of death";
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
    private final FamilyContextService familyContextService;
    private final ApprovalPolicyService approvalPolicyService;
    private final ChangeRequestSubmissionService changeRequestSubmissionService;

    @Transactional
    public PersonResponse create(CreatePersonRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateLifeDates(request.dateOfBirth(), request.dateOfDeath());
        Person person = personMapper.toEntity(request);
        person.setFamilyId(familyId);
        person.setCreatedByUserId(
                familyContextService.getCurrentUserDetails().map(AppUserDetails::getId).orElse(null));
        normalizePersonFields(person);
        Person saved = personRepository.save(person);

        List<PersonAdditionalFieldValue> savedFields =
                syncAdditionalFields(saved, familyId, request.additionalFields(), List.of());

        piiAuditLogger.logPersonAccess("CREATE", saved.getId());
        log.info("Created person personId={} familyId={}", saved.getId(), familyId);
        return toResponse(saved, savedFields, List.of());
    }

    @Transactional(readOnly = true)
    public PersonResponse getById(Long id) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Person person = findPersonOrThrow(id, familyId);
        List<PersonAdditionalFieldValue> fields =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(id);
        List<PersonPhotoResponse> photos =
                piiMaskingService.canReadPhotos() ? personPhotoService.findPhotosByPersonId(id) : List.of();
        piiAuditLogger.logPersonAccess("READ", id);
        return toResponse(person, fields, photos);
    }

    @Transactional(readOnly = true)
    public Page<PersonResponse> search(PersonSearchCriteria criteria, Pageable pageable) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateSort(pageable);
        Page<Person> page = personRepository.findAll(PersonSpecifications.matchesCriteria(familyId, criteria), pageable);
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
        Set<Long> unmaskedPersonIds = piiMaskingService.resolveUnmaskedPersonIdsForCurrentUser();

        return page.map(person -> piiMaskingService.mask(
                personMapper.toResponse(
                        person,
                        fieldsByPersonId.getOrDefault(person.getId(), List.of()),
                        photosByPersonId.getOrDefault(person.getId(), List.of())),
                unmaskedPersonIds));
    }

    @Transactional(readOnly = true)
    public List<PersonResponse> getAllByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Long familyId = familyContextService.requireCurrentFamilyId();
        List<Person> persons = personRepository.findAllByIdInAndFamilyId(ids, familyId).stream()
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
        Set<Long> unmaskedPersonIds = piiMaskingService.resolveUnmaskedPersonIdsForCurrentUser();
        return persons.stream()
                .map(person -> piiMaskingService.mask(
                        personMapper.toResponse(
                                person,
                                fieldsByPersonId.getOrDefault(person.getId(), List.of()),
                                photosByPersonId.getOrDefault(person.getId(), List.of())),
                        unmaskedPersonIds))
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
    public MutationOutcome<PersonResponse> update(Long id, UpdatePersonRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateLifeDates(request.dateOfBirth(), request.dateOfDeath());
        Person person = findPersonOrThrow(id, familyId);
        enforcePiiWriteAuthorization(person, request);
        List<PersonAdditionalFieldValue> existing =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(id);
        validateAdditionalFieldWriteAuthorization(familyId, request.additionalFields(), existing);

        if (approvalPolicyService.requiresApprovalForPersonMutation(person)) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PERSON_UPDATE, id, null, id, request));
        }

        return MutationOutcome.applied(applyUpdateInternal(person, familyId, request, existing));
    }

    @Transactional
    public PersonResponse applyUpdate(Long id, UpdatePersonRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        validateLifeDates(request.dateOfBirth(), request.dateOfDeath());
        Person person = findPersonOrThrow(id, familyId);
        enforcePiiWriteAuthorization(person, request);
        List<PersonAdditionalFieldValue> existing =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(id);
        return applyUpdateInternal(person, familyId, request, existing);
    }

    private PersonResponse applyUpdateInternal(
            Person person,
            Long familyId,
            UpdatePersonRequest request,
            List<PersonAdditionalFieldValue> existing) {
        personMapper.updateEntity(request, person);
        normalizePersonFields(person);
        Person saved = personRepository.save(person);

        List<PersonAdditionalFieldValue> synced =
                syncAdditionalFields(saved, familyId, request.additionalFields(), existing);
        List<PersonPhotoResponse> photos = piiMaskingService.canReadPhotos()
                ? personPhotoService.findPhotosByPersonId(saved.getId())
                : List.of();

        piiAuditLogger.logPersonAccess("UPDATE", saved.getId());
        log.info("Updated person personId={} familyId={}", saved.getId(), familyId);
        return toResponse(saved, synced, photos);
    }

    @Transactional
    public PersonResponse updateOwnPrivacy(UpdateOwnPrivacyRequest request) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Long personId = piiMaskingService
                .getCurrentUserPersonId()
                .orElseThrow(() -> new DomainValidationException("Current user is not linked to a person"));
        Person person = findPersonOrThrow(personId, familyId);
        person.setPiiVisibility(request.piiVisibility());
        Person saved = personRepository.save(person);

        List<PersonAdditionalFieldValue> fields =
                additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(personId);
        List<PersonPhotoResponse> photos =
                piiMaskingService.canReadPhotos() ? personPhotoService.findPhotosByPersonId(personId) : List.of();

        piiAuditLogger.logPersonAccess("UPDATE_PRIVACY", saved.getId());
        log.info("Updated person privacy personId={} piiVisibility={}", saved.getId(), saved.getPiiVisibility());
        return toResponse(saved, fields, photos);
    }

    @Transactional
    public MutationOutcome<Void> delete(Long id) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Person person = findPersonOrThrow(id, familyId);
        if (approvalPolicyService.requiresApprovalForPersonMutation(person)) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PERSON_DELETE, id, null, id, null));
        }
        applyDeleteInternal(id, familyId);
        return MutationOutcome.appliedVoid();
    }

    @Transactional
    public void applyDelete(Long id) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (!personRepository.existsByIdAndFamilyId(id, familyId)) {
            throw new ResourceNotFoundException("Person not found with id: " + id);
        }
        applyDeleteInternal(id, familyId);
    }

    private void applyDeleteInternal(Long id, Long familyId) {
        personPhotoService.scheduleCleanupForPerson(id);
        personRepository.deleteById(id);
        piiAuditLogger.logPersonAccess("DELETE", id);
        log.info("Deleted person personId={} familyId={}", id, familyId);
    }

    private Person findPersonOrThrow(Long id, Long familyId) {
        return personRepository
                .findByIdAndFamilyId(id, familyId)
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

    private void validateLifeDates(String dateOfBirth, String dateOfDeath) {
        LocalDate today = LocalDate.now(ZoneId.systemDefault());
        Optional<PartialDate> parsedDob = PartialDate.parseOptional(dateOfBirth, DATE_OF_BIRTH_FIELD);
        Optional<PartialDate> parsedDod = PartialDate.parseOptional(dateOfDeath, DATE_OF_DEATH_FIELD);

        parsedDob.ifPresent(dob -> {
            if (dob.isInFuture(today)) {
                throw new DomainValidationException("Date of birth cannot be in the future");
            }
        });
        parsedDod.ifPresent(dod -> {
            if (dod.isInFuture(today)) {
                throw new DomainValidationException("Date of death cannot be in the future");
            }
        });
        parsedDob.ifPresent(dob -> parsedDod.ifPresent(dod -> {
            if (dod.isBefore(dob)) {
                throw new DomainValidationException("dateOfDeath must not be before dateOfBirth");
            }
        }));
    }

    private void enforcePiiWriteAuthorization(Person existing, UpdatePersonRequest request) {
        String normalizedRequestedDob = PartialDate.normalize(request.dateOfBirth(), DATE_OF_BIRTH_FIELD);
        String normalizedRequestedDod = PartialDate.normalize(request.dateOfDeath(), DATE_OF_DEATH_FIELD);
        String normalizedRequestedAddress = trimToNull(request.address());
        boolean dobChanged = !Objects.equals(existing.getDateOfBirth(), normalizedRequestedDob);
        boolean dodChanged = !Objects.equals(existing.getDateOfDeath(), normalizedRequestedDod);
        boolean addressChanged = !Objects.equals(existing.getAddress(), normalizedRequestedAddress);
        boolean visibilityChanged =
                request.piiVisibility() != null && request.piiVisibility() != existing.getPiiVisibility();
        if ((dobChanged || dodChanged || addressChanged || visibilityChanged)
                && !piiMaskingService.canWriteFullPii()) {
            throw new AccessDeniedException(
                    "Updating person PII fields (dateOfBirth, dateOfDeath, address, piiVisibility) requires ACCESS_PERSON_PII_WRITE authority");
        }
    }

    private void enforceSensitiveAdditionalFieldWriteAuthorization(
            List<PersonAdditionalFieldValue> toDelete,
            Map<AdditionalFieldDefinition, String> resolved,
            Map<Long, PersonAdditionalFieldValue> existingByDefId) {
        if (piiMaskingService.canWriteFullPii()) {
            return;
        }
        boolean deletingSensitive =
                toDelete.stream().anyMatch(value -> value.getFieldDefinition().isSensitive());
        boolean changingSensitive = resolved.entrySet().stream().anyMatch(entry -> {
            AdditionalFieldDefinition definition = entry.getKey();
            if (!definition.isSensitive()) {
                return false;
            }
            PersonAdditionalFieldValue existing = existingByDefId.get(definition.getId());
            return existing == null || !Objects.equals(existing.getStringValue(), entry.getValue());
        });
        if (deletingSensitive || changingSensitive) {
            throw new AccessDeniedException(
                    "Updating sensitive additional fields requires ACCESS_PERSON_PII_WRITE authority");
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
        person.setDateOfBirth(PartialDate.normalize(person.getDateOfBirth(), DATE_OF_BIRTH_FIELD));
        person.setDateOfDeath(PartialDate.normalize(person.getDateOfDeath(), DATE_OF_DEATH_FIELD));
        person.setPlaceOfBirth(trimToNull(person.getPlaceOfBirth()));
        person.setAlias(trimToNull(person.getAlias()));
        person.setAddress(trimToNull(person.getAddress()));
        if (person.getPiiVisibility() == null) {
            person.setPiiVisibility(PiiVisibility.MASKED);
        }
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private void validateAdditionalFieldWriteAuthorization(
            Long familyId,
            Map<String, String> requestedFields,
            List<PersonAdditionalFieldValue> existingValues) {
        Map<AdditionalFieldDefinition, String> resolved = resolveAdditionalFields(requestedFields, familyId);
        Map<Long, PersonAdditionalFieldValue> existingByDefId = existingValues.stream()
                .collect(Collectors.toMap(
                        value -> value.getFieldDefinition().getId(), Function.identity()));
        Map<Long, AdditionalFieldDefinition> targetDefsById = resolved.keySet().stream()
                .collect(Collectors.toMap(AdditionalFieldDefinition::getId, Function.identity()));
        List<PersonAdditionalFieldValue> toDelete = existingValues.stream()
                .filter(existing -> !targetDefsById.containsKey(existing.getFieldDefinition().getId()))
                .toList();
        enforceSensitiveAdditionalFieldWriteAuthorization(toDelete, resolved, existingByDefId);
    }

    private List<PersonAdditionalFieldValue> syncAdditionalFields(
            Person person,
            Long familyId,
            Map<String, String> requestedFields,
            List<PersonAdditionalFieldValue> existingValues) {
        Map<AdditionalFieldDefinition, String> resolved = resolveAdditionalFields(requestedFields, familyId);

        Map<Long, PersonAdditionalFieldValue> existingByDefId = existingValues.stream()
                .collect(Collectors.toMap(
                        value -> value.getFieldDefinition().getId(), Function.identity()));

        Map<Long, AdditionalFieldDefinition> targetDefsById = resolved.keySet().stream()
                .collect(Collectors.toMap(AdditionalFieldDefinition::getId, Function.identity()));

        List<PersonAdditionalFieldValue> toDelete = existingValues.stream()
                .filter(existing -> !targetDefsById.containsKey(existing.getFieldDefinition().getId()))
                .toList();

        enforceSensitiveAdditionalFieldWriteAuthorization(toDelete, resolved, existingByDefId);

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

    private Map<AdditionalFieldDefinition, String> resolveAdditionalFields(
            Map<String, String> requestedFields, Long familyId) {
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
                additionalFieldDefinitionRepository.findByLowerNameInVisibleForFamily(
                        normalizedInput.keySet(), familyId);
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
