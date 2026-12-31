package com.id.k3.familytree.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import com.id.k3.familytree.photo.dto.PhotoContent;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PersonPhotoServiceTest {

    private static final byte[] SAMPLE_JPEG = createValidJpeg();

    @Mock
    private PersonRepository personRepository;

    @Mock
    private PersonPhotoRepository personPhotoRepository;

    @Mock
    private PhotoStorage photoStorage;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private ApprovalPolicyService approvalPolicyService;

    @Mock
    private ChangeRequestSubmissionService changeRequestSubmissionService;

    private PersonPhotoService service;

    @BeforeEach
    void setUp() {
        lenient().when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        lenient().when(approvalPolicyService.requiresApprovalForPersonMutation(any())).thenReturn(false);
        PhotoStorageProperties properties =
                new PhotoStorageProperties("./data/photos", 1024 * 1024, Set.of("image/jpeg", "image/png"));
        PhotoContentValidator validator = new PhotoContentValidator(properties);
        PersonPhotoMapper mapper = Mappers.getMapper(PersonPhotoMapper.class);
        service = new PersonPhotoService(
                personRepository,
                personPhotoRepository,
                photoStorage,
                validator,
                new PhotoMetadataStripper(properties),
                mapper,
                eventPublisher,
                piiAuditLogger,
                familyContextService,
                approvalPolicyService,
                changeRequestSubmissionService);
    }

    private static byte[] createValidJpeg() {
        try {
            BufferedImage image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "jpg", out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void uploadStoresFirstPhotoAsPrimaryAndPublishesRollbackGuard() {
        Person person = new Person("Putu Ady", "1975-10-06", "Denpasar", PersonSex.M, null, null);
        ReflectionTestUtils.setField(person, "id", 10L);

        MockMultipartFile file = new MockMultipartFile("file", "folder/portrait.jpg", "image/jpeg", SAMPLE_JPEG);

        when(personRepository.findByIdAndFamilyId(10L, 1L)).thenReturn(Optional.of(person));
        when(personPhotoRepository.findByPersonId(10L)).thenReturn(Optional.empty());
        when(personPhotoRepository.save(any(PersonPhoto.class))).thenAnswer(invocation -> {
            PersonPhoto entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 100L);
            return entity;
        });

        MutationOutcome<PersonPhotoResponse> outcome = service.upload(10L, file, "  Family portrait  ", null);
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PersonPhotoResponse response = ((MutationOutcome.Applied<PersonPhotoResponse>) outcome).result();

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.url()).isEqualTo("/persons/10/photos/100");
        assertThat(response.contentType()).isEqualTo("image/jpeg");
        assertThat(response.fileSize()).isPositive();
        assertThat(response.caption()).isEqualTo("Family portrait");
        assertThat(response.primary()).isTrue();

        verify(photoStorage).store(anyString(), any(byte[].class));
        verify(eventPublisher).publishEvent(any(PhotoFileStoredEvent.class));
        verify(piiAuditLogger).logPersonPhotoAccess("PHOTO_UPLOAD", 10L, 100L);
    }

    @Test
    void uploadReplacesExistingPhotoAndSchedulesOldFileCleanup() {
        Person person = new Person("Putu Ady", "1975-10-06", "Denpasar", PersonSex.M, null, null);
        ReflectionTestUtils.setField(person, "id", 10L);
        PersonPhoto existing = new PersonPhoto(
                person, "families/1/persons/10/old.jpg", "image/jpeg", 50L, "old.jpg", "Old", true, Instant.now());
        ReflectionTestUtils.setField(existing, "id", 99L);

        MockMultipartFile file = new MockMultipartFile("file", "new.jpg", "image/jpeg", SAMPLE_JPEG);

        when(personRepository.findByIdAndFamilyId(10L, 1L)).thenReturn(Optional.of(person));
        when(personPhotoRepository.findByPersonId(10L)).thenReturn(Optional.of(existing));
        when(personPhotoRepository.save(any(PersonPhoto.class))).thenAnswer(invocation -> {
            PersonPhoto entity = invocation.getArgument(0);
            ReflectionTestUtils.setField(entity, "id", 101L);
            return entity;
        });

        MutationOutcome<PersonPhotoResponse> outcome = service.upload(10L, file, "New portrait", false);
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PersonPhotoResponse response = ((MutationOutcome.Applied<PersonPhotoResponse>) outcome).result();

        assertThat(response.id()).isEqualTo(101L);
        assertThat(response.caption()).isEqualTo("New portrait");
        assertThat(response.primary()).isTrue();

        verify(personPhotoRepository).delete(existing);
        verify(personPhotoRepository).flush();
        verify(eventPublisher).publishEvent(new PhotoFilesDeletedEvent(List.of("families/1/persons/10/old.jpg")));
        verify(eventPublisher).publishEvent(any(PhotoFileStoredEvent.class));
        verify(piiAuditLogger).logPersonPhotoAccess("PHOTO_UPLOAD", 10L, 101L);
    }

    @Test
    void uploadThrowsNotFoundWhenPersonMissing() {
        MockMultipartFile file = new MockMultipartFile("file", "a.jpg", "image/jpeg", SAMPLE_JPEG);
        when(personRepository.findByIdAndFamilyId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.upload(99L, file, null, null))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void loadContentReturnsResourceAndHeadersMetadata() {
        Person person = new Person("Made Diaz", "1983-05-28", "Denpasar", PersonSex.M, null, null);
        ReflectionTestUtils.setField(person, "id", 3L);
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        PersonPhoto photo = new PersonPhoto(
                person, "persons/3/uuid.jpg", "image/jpeg", SAMPLE_JPEG.length, "pic.jpg", null, true, now);
        ReflectionTestUtils.setField(photo, "id", 7L);

        when(personPhotoRepository.findByIdAndPersonIdAndPersonFamilyId(7L, 3L, 1L)).thenReturn(Optional.of(photo));
        when(photoStorage.load("persons/3/uuid.jpg")).thenReturn(new ByteArrayResource(SAMPLE_JPEG));

        PhotoContent content = service.loadContent(3L, 7L);

        assertThat(content.contentType()).isEqualTo("image/jpeg");
        assertThat(content.fileSize()).isEqualTo(SAMPLE_JPEG.length);
        assertThat(content.eTag()).isEqualTo("\"7-" + now.toEpochMilli() + "\"");
    }

    @Test
    void deleteRemovesPhotoAndPublishesPostCommitCleanupEvent() {
        Person person = new Person("Made Diaz", "1983-05-28", "Denpasar", PersonSex.M, null, null);
        ReflectionTestUtils.setField(person, "id", 3L);
        PersonPhoto primaryPhoto = new PersonPhoto(
                person, "persons/3/p1.jpg", "image/jpeg", 10L, null, null, true, Instant.now());
        ReflectionTestUtils.setField(primaryPhoto, "id", 1L);

        when(personPhotoRepository.findByIdAndPersonIdAndPersonFamilyId(1L, 3L, 1L))
                .thenReturn(Optional.of(primaryPhoto));

        service.delete(3L, 1L);

        verify(personPhotoRepository).delete(primaryPhoto);
        verify(personPhotoRepository).flush();
        verify(eventPublisher).publishEvent(new PhotoFilesDeletedEvent(List.of("persons/3/p1.jpg")));
    }

    @Test
    void findPhotosByPersonIdsGroupsResponsesByPersonId() {
        Person p1 = new Person("Person One", "1980-01-01", "Bali", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p1, "id", 1L);
        PersonPhoto photo = new PersonPhoto(
                p1, "persons/1/a.jpg", "image/jpeg", 10L, null, null, true, Instant.now());
        ReflectionTestUtils.setField(photo, "id", 50L);

        when(personPhotoRepository.findByPersonIdInOrderByPersonIdAscPrimaryDescCreatedAtAscIdAsc(List.of(1L, 2L)))
                .thenReturn(List.of(photo));

        var grouped = service.findPhotosByPersonIds(List.of(1L, 2L));

        assertThat(grouped).containsOnlyKeys(1L);
        assertThat(grouped.get(1L)).hasSize(1);
        assertThat(grouped.get(1L).getFirst().url()).isEqualTo("/persons/1/photos/50");
    }

    @Test
    void scheduleCleanupForPersonPublishesDeleteEventForAllStoredPhotos() {
        Person p7 = new Person("Seven", "1990-01-01", "Bali", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p7, "id", 7L);
        PersonPhoto photo = new PersonPhoto(
                p7, "persons/7/abc.jpg", "image/jpeg", 1234L, "portrait.jpg", null, true, Instant.now());

        when(personPhotoRepository.findByPersonIdOrderByPrimaryDescCreatedAtAscIdAsc(7L))
                .thenReturn(List.of(photo));

        service.scheduleCleanupForPerson(7L);

        verify(eventPublisher).publishEvent(new PhotoFilesDeletedEvent(List.of("persons/7/abc.jpg")));
    }
}
