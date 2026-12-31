package com.id.k3.familytree.photo;

import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.ChangeRequestType;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.approval.dto.StagedPhotoPayload;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.photo.PhotoContentValidator.ValidatedPhoto;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import com.id.k3.familytree.photo.dto.PhotoContent;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import java.io.IOException;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Application service for uploading, listing, serving, and deleting person photos.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class PersonPhotoService {

    private static final int MAX_CAPTION_LENGTH = 500;
    private static final int MAX_ORIGINAL_FILENAME_LENGTH = 255;

    private final PersonRepository personRepository;
    private final PersonPhotoRepository personPhotoRepository;
    private final PhotoStorage photoStorage;
    private final PhotoContentValidator photoContentValidator;
    private final PhotoMetadataStripper photoMetadataStripper;
    private final PersonPhotoMapper personPhotoMapper;
    private final ApplicationEventPublisher eventPublisher;
    private final PiiAuditLogger piiAuditLogger;
    private final FamilyContextService familyContextService;
    private final ApprovalPolicyService approvalPolicyService;
    private final ChangeRequestSubmissionService changeRequestSubmissionService;

    @Transactional
    public MutationOutcome<PersonPhotoResponse> upload(
            Long personId, MultipartFile file, String caption, Boolean primary) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Person person = personRepository
                .findByIdAndFamilyId(personId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + personId));

        if (file == null || file.isEmpty()) {
            throw new DomainValidationException("Photo file must not be empty");
        }

        String normalizedCaption = normalizeCaption(caption);
        byte[] rawContent = readBytes(file);
        ValidatedPhoto validated = photoContentValidator.validate(rawContent);
        byte[] sanitizedContent = photoMetadataStripper.stripMetadata(rawContent, validated.contentType());
        String originalFilename = sanitizeOriginalFilename(file.getOriginalFilename());

        if (approvalPolicyService.requiresApprovalForPersonMutation(person)) {
            String stagedKey =
                    "families/" + familyId + "/change-requests/" + UUID.randomUUID() + validated.extension();
            photoStorage.store(stagedKey, sanitizedContent);
            eventPublisher.publishEvent(new PhotoFileStoredEvent(stagedKey));
            StagedPhotoPayload payload = new StagedPhotoPayload(
                    validated.contentType(),
                    sanitizedContent.length,
                    originalFilename,
                    normalizedCaption,
                    primary);
            return MutationOutcome.pending(
                    changeRequestSubmissionService.submitStagedPhotoUpload(personId, stagedKey, payload));
        }

        String storageKey =
                "families/" + familyId + "/persons/" + personId + "/" + UUID.randomUUID() + validated.extension();
        photoStorage.store(storageKey, sanitizedContent);
        eventPublisher.publishEvent(new PhotoFileStoredEvent(storageKey));

        return MutationOutcome.applied(savePhotoRecord(
                person,
                storageKey,
                validated.contentType(),
                sanitizedContent.length,
                originalFilename,
                normalizedCaption));
    }

    @Transactional
    public PersonPhotoResponse applyStagedPhotoUpload(
            Long personId, String stagedStorageKey, StagedPhotoPayload payload) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        Person person = personRepository
                .findByIdAndFamilyId(personId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException("Person not found with id: " + personId));
        return savePhotoRecord(
                person,
                stagedStorageKey,
                payload.contentType(),
                payload.fileSize(),
                payload.originalFilename(),
                payload.caption());
    }

    private PersonPhotoResponse savePhotoRecord(
            Person person,
            String storageKey,
            String contentType,
            long fileSize,
            String originalFilename,
            String caption) {
        Long personId = person.getId();
        Optional<PersonPhoto> existingPhoto = personPhotoRepository.findByPersonId(personId);
        if (existingPhoto.isPresent()) {
            PersonPhoto previous = existingPhoto.get();
            String previousStorageKey = previous.getStorageKey();
            personPhotoRepository.delete(previous);
            personPhotoRepository.flush();
            eventPublisher.publishEvent(new PhotoFilesDeletedEvent(List.of(previousStorageKey)));
        }

        PersonPhoto photo = new PersonPhoto(
                person,
                storageKey,
                contentType,
                fileSize,
                originalFilename,
                caption,
                true,
                Instant.now());
        PersonPhoto saved = personPhotoRepository.save(photo);

        piiAuditLogger.logPersonPhotoAccess("PHOTO_UPLOAD", personId, saved.getId());
        log.info("Uploaded photo photoId={} personId={} size={}", saved.getId(), personId, saved.getFileSize());
        return personPhotoMapper.toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<PersonPhotoResponse> listByPerson(Long personId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        if (!personRepository.existsByIdAndFamilyId(personId, familyId)) {
            throw new ResourceNotFoundException("Person not found with id: " + personId);
        }
        piiAuditLogger.logPersonAccess("PHOTO_LIST", personId);
        return loadPhotosByPersonId(personId);
    }

    @Transactional(readOnly = true)
    public List<PersonPhotoResponse> findPhotosByPersonId(Long personId) {
        return loadPhotosByPersonId(personId);
    }

    private List<PersonPhotoResponse> loadPhotosByPersonId(Long personId) {
        return personPhotoRepository.findByPersonIdOrderByPrimaryDescCreatedAtAscIdAsc(personId).stream()
                .map(personPhotoMapper::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<Long, List<PersonPhotoResponse>> findPhotosByPersonIds(Collection<Long> personIds) {
        if (personIds == null || personIds.isEmpty()) {
            return Map.of();
        }
        return personPhotoRepository
                .findByPersonIdInOrderByPersonIdAscPrimaryDescCreatedAtAscIdAsc(personIds)
                .stream()
                .collect(Collectors.groupingBy(
                        photo -> photo.getPerson().getId(),
                        Collectors.mapping(personPhotoMapper::toResponse, Collectors.toList())));
    }

    @Transactional
    public void scheduleCleanupForPerson(Long personId) {
        List<String> storageKeys = personPhotoRepository
                .findByPersonIdOrderByPrimaryDescCreatedAtAscIdAsc(personId)
                .stream()
                .map(PersonPhoto::getStorageKey)
                .toList();
        if (!storageKeys.isEmpty()) {
            eventPublisher.publishEvent(new PhotoFilesDeletedEvent(storageKeys));
        }
    }

    @Transactional(readOnly = true)
    public PhotoContent loadContent(Long personId, Long photoId) {
        PersonPhoto photo = findPhotoOrThrow(personId, photoId);
        Resource resource = photoStorage.load(photo.getStorageKey());
        String eTag = "\"" + photo.getId() + "-" + photo.getCreatedAt().toEpochMilli() + "\"";
        piiAuditLogger.logPersonPhotoAccess("PHOTO_DOWNLOAD", personId, photoId);
        return new PhotoContent(resource, photo.getContentType(), photo.getFileSize(), eTag);
    }

    @Transactional
    public MutationOutcome<PersonPhotoResponse> setPrimary(Long personId, Long photoId) {
        PersonPhoto target = findPhotoOrThrow(personId, photoId);
        if (approvalPolicyService.requiresApprovalForPersonMutation(target.getPerson())) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PHOTO_SET_PRIMARY, personId, null, photoId, null));
        }
        return MutationOutcome.applied(applySetPrimaryInternal(target, personId, photoId));
    }

    @Transactional
    public PersonPhotoResponse applySetPrimary(Long personId, Long photoId) {
        PersonPhoto target = findPhotoOrThrow(personId, photoId);
        return applySetPrimaryInternal(target, personId, photoId);
    }

    private PersonPhotoResponse applySetPrimaryInternal(PersonPhoto target, Long personId, Long photoId) {
        if (!target.isPrimary()) {
            target.setPrimary(true);
            target = personPhotoRepository.save(target);
        }
        piiAuditLogger.logPersonPhotoAccess("PHOTO_SET_PRIMARY", personId, photoId);
        log.info("Set primary photo photoId={} personId={}", photoId, personId);
        return personPhotoMapper.toResponse(target);
    }

    @Transactional
    public MutationOutcome<Void> delete(Long personId, Long photoId) {
        PersonPhoto photo = findPhotoOrThrow(personId, photoId);
        if (approvalPolicyService.requiresApprovalForPersonMutation(photo.getPerson())) {
            return MutationOutcome.pending(changeRequestSubmissionService.submit(
                    ChangeRequestType.PHOTO_DELETE, personId, null, photoId, null));
        }
        applyDeleteInternal(photo, personId, photoId);
        return MutationOutcome.appliedVoid();
    }

    @Transactional
    public void applyDelete(Long personId, Long photoId) {
        PersonPhoto photo = findPhotoOrThrow(personId, photoId);
        applyDeleteInternal(photo, personId, photoId);
    }

    private void applyDeleteInternal(PersonPhoto photo, Long personId, Long photoId) {
        String storageKey = photo.getStorageKey();

        personPhotoRepository.delete(photo);
        personPhotoRepository.flush();

        eventPublisher.publishEvent(new PhotoFilesDeletedEvent(List.of(storageKey)));
        piiAuditLogger.logPersonPhotoAccess("PHOTO_DELETE", personId, photoId);
        log.info("Deleted photo photoId={} personId={}", photoId, personId);
    }

    private PersonPhoto findPhotoOrThrow(Long personId, Long photoId) {
        Long familyId = familyContextService.requireCurrentFamilyId();
        return personPhotoRepository
                .findByIdAndPersonIdAndPersonFamilyId(photoId, personId, familyId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Photo not found with id: " + photoId + " for person: " + personId));
    }

    private byte[] readBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw new PhotoStorageException("Failed to read uploaded photo bytes", ex);
        }
    }

    private String normalizeCaption(String caption) {
        if (caption == null) {
            return null;
        }
        String trimmed = caption.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > MAX_CAPTION_LENGTH) {
            throw new DomainValidationException("Caption must not exceed " + MAX_CAPTION_LENGTH + " characters");
        }
        return trimmed;
    }

    private String sanitizeOriginalFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return null;
        }
        String cleaned = originalFilename.replace('\\', '/');
        int lastSlash = cleaned.lastIndexOf('/');
        if (lastSlash >= 0) {
            cleaned = cleaned.substring(lastSlash + 1);
        }
        cleaned = cleaned.trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        return cleaned.length() > MAX_ORIGINAL_FILENAME_LENGTH
                ? cleaned.substring(0, MAX_ORIGINAL_FILENAME_LENGTH)
                : cleaned;
    }
}
