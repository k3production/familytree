package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.ArgumentMatchers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PersonServiceTest {

    @Mock
    private PersonRepository personRepository;

    @Mock
    private PersonAdditionalFieldValueRepository additionalFieldValueRepository;

    @Mock
    private AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;

    @Mock
    private PersonPhotoService personPhotoService;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    private PersonService personService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        PersonMapper personMapper = Mappers.getMapper(PersonMapper.class);
        personService = new PersonService(
                personRepository,
                additionalFieldValueRepository,
                additionalFieldDefinitionRepository,
                personPhotoService,
                personMapper,
                new PiiMaskingService(),
                piiAuditLogger);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createPersistsNormalizedPersonAndTypedAdditionalFields() {
        CreatePersonRequest request = new CreatePersonRequest(
                "  Ketut Pedungan Surata  ",
                LocalDate.of(1944, 1, 16),
                null,
                "  Denpasar  ",
                PersonSex.M,
                "  ",
                "  Jl. Merdeka 10  ",
                Map.of("height_cm", "172.5", "occupation", "Teacher"));

        AdditionalFieldDefinition heightDef =
                new AdditionalFieldDefinition("height_cm", "Height (cm)", AdditionalFieldType.NUMBER);
        ReflectionTestUtils.setField(heightDef, "id", 10L);
        AdditionalFieldDefinition occupationDef =
                new AdditionalFieldDefinition("occupation", "Occupation", AdditionalFieldType.STRING);
        ReflectionTestUtils.setField(occupationDef, "id", 11L);

        when(personRepository.save(any(Person.class))).thenAnswer(invocation -> {
            Person saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });
        when(additionalFieldDefinitionRepository.findByNameInIgnoreCase(anyCollection()))
                .thenReturn(List.of(heightDef, occupationDef));
        when(additionalFieldValueRepository.saveAll(anyCollection()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PersonResponse response = personService.create(request);

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.fullName()).isEqualTo("Ketut Pedungan Surata");
        assertThat(response.placeOfBirth()).isEqualTo("Denpasar");
        assertThat(response.alias()).isNull();
        assertThat(response.address()).isEqualTo("Jl. Merdeka 10");
        assertThat(response.additionalFields()).hasSize(2);
        assertThat(response.additionalFields().get(0).name()).isEqualTo("height_cm");
        assertThat(response.additionalFields().get(0).value()).isEqualTo(new BigDecimal("172.5"));
        assertThat(response.additionalFields().get(1).name()).isEqualTo("occupation");
        assertThat(response.additionalFields().get(1).value()).isEqualTo("Teacher");
    }

    @Test
    void createRejectsUnknownAdditionalField() {
        CreatePersonRequest request = new CreatePersonRequest(
                "Made Diaz",
                LocalDate.of(1983, 5, 28),
                null,
                "Denpasar",
                PersonSex.M,
                "Diaz",
                null,
                Map.of("unknown_key", "abc"));

        when(personRepository.save(any(Person.class))).thenAnswer(invocation -> {
            Person saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 2L);
            return saved;
        });
        when(additionalFieldDefinitionRepository.findByNameInIgnoreCase(anyCollection()))
                .thenReturn(List.of());

        assertThatThrownBy(() -> personService.create(request))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("unknown_key");
    }

    @Test
    void getByIdThrowsNotFoundWhenMissing() {
        when(personRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> personService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void searchBatchLoadsAdditionalFieldsForPagedResults() {
        Person p1 = new Person("Person One", LocalDate.of(1980, 1, 1), "Jakarta", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p1, "id", 1L);
        Person p2 = new Person("Person Two", LocalDate.of(1982, 2, 2), "Bandung", PersonSex.F, null, null);
        ReflectionTestUtils.setField(p2, "id", 2L);

        AdditionalFieldDefinition birthOrderDef =
                new AdditionalFieldDefinition("birth_order", "Birth Order", AdditionalFieldType.NUMBER);
        PersonAdditionalFieldValue v1 = new PersonAdditionalFieldValue(p1, birthOrderDef, "1");

        Page<Person> page = new PageImpl<>(List.of(p1, p2), PageRequest.of(0, 10), 2);
        when(personRepository.findAll(ArgumentMatchers.<Specification<Person>>any(), any(Pageable.class)))
                .thenReturn(page);
        when(additionalFieldValueRepository.findByPersonIdInOrderByPersonIdAscFieldDefinitionNameAsc(List.of(1L, 2L)))
                .thenReturn(List.of(v1));

        Page<PersonResponse> result =
                personService.search(new PersonSearchCriteria("Person", null), PageRequest.of(0, 10));

        assertThat(result.getTotalElements()).isEqualTo(2);
        assertThat(result.getContent().get(0).additionalFields()).hasSize(1);
        assertThat(result.getContent().get(0).additionalFields().get(0).value()).isEqualTo(new BigDecimal("1"));
        assertThat(result.getContent().get(1).additionalFields()).isEmpty();
    }

    @Test
    void updateSyncsBasicAndAdditionalFields() {
        Person existing = new Person("Old Name", LocalDate.of(1980, 1, 1), "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 5L);

        AdditionalFieldDefinition occupationDef =
                new AdditionalFieldDefinition("occupation", "Occupation", AdditionalFieldType.STRING);
        ReflectionTestUtils.setField(occupationDef, "id", 10L);
        AdditionalFieldDefinition hobbyDef =
                new AdditionalFieldDefinition("hobby", "Hobby", AdditionalFieldType.STRING);
        ReflectionTestUtils.setField(hobbyDef, "id", 11L);
        AdditionalFieldDefinition anniversaryDef =
                new AdditionalFieldDefinition("anniversary", "Anniversary", AdditionalFieldType.DATE);
        ReflectionTestUtils.setField(anniversaryDef, "id", 12L);

        PersonAdditionalFieldValue existingOccupation =
                new PersonAdditionalFieldValue(existing, occupationDef, "Clerk");
        PersonAdditionalFieldValue existingHobby =
                new PersonAdditionalFieldValue(existing, hobbyDef, "Chess");

        UpdatePersonRequest request = new UpdatePersonRequest(
                "New Name",
                LocalDate.of(1981, 3, 4),
                null,
                "New City",
                PersonSex.F,
                null,
                "New St",
                Map.of("occupation", "Architect", "anniversary", "2010-06-15"));

        when(personRepository.findById(5L)).thenReturn(Optional.of(existing));
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(5L))
                .thenReturn(List.of(existingOccupation, existingHobby));
        when(additionalFieldDefinitionRepository.findByNameInIgnoreCase(anyCollection()))
                .thenReturn(List.of(occupationDef, anniversaryDef));
        when(additionalFieldValueRepository.saveAll(anyCollection()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        PersonResponse response = personService.update(5L, request);

        verify(additionalFieldValueRepository).deleteAllInBatch(List.of(existingHobby));
        assertThat(response.fullName()).isEqualTo("New Name");
        assertThat(response.sex()).isEqualTo(PersonSex.F);
        assertThat(response.alias()).isNull();
        assertThat(response.additionalFields()).hasSize(2);
        assertThat(response.additionalFields().get(0).name()).isEqualTo("anniversary");
        assertThat(response.additionalFields().get(0).value()).isEqualTo(LocalDate.of(2010, 6, 15));
        assertThat(response.additionalFields().get(1).name()).isEqualTo("occupation");
        assertThat(response.additionalFields().get(1).value()).isEqualTo("Architect");
    }

    @Test
    void deleteRemovesExistingSchedulesPhotoCleanupAndThrowsWhenMissing() {
        when(personRepository.existsById(7L)).thenReturn(true);
        when(personRepository.existsById(8L)).thenReturn(false);

        personService.delete(7L);
        verify(personPhotoService).scheduleCleanupForPerson(7L);
        verify(personRepository).deleteById(7L);

        assertThatThrownBy(() -> personService.delete(8L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(personPhotoService, never()).scheduleCleanupForPerson(8L);
        verify(personRepository, never()).deleteById(8L);
    }

    @Test
    void searchPassesCriteriaToRepository() {
        when(personRepository.findAll(ArgumentMatchers.<Specification<Person>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());

        PersonSearchCriteria criteria = new PersonSearchCriteria("Surata", "Ketut");
        PageRequest pageable = PageRequest.of(0, 5);

        Page<PersonResponse> empty = personService.search(criteria, pageable);
        assertThat(empty.getContent()).isEmpty();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(personRepository).findAll(ArgumentMatchers.<Specification<Person>>any(), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5);
    }

    @Test
    void getByIdMasksPiiForLivingPersonOmitsPhotosWithoutPhotoReadAndAuditsRead() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "viewer",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_READ"))));
        LocalDate dob = LocalDate.now().minusYears(30).plusDays(1);
        Person person = new Person(
                "Ketut Surata", dob, "Denpasar", PersonSex.M, "Surata", "Jl. Merdeka 10");
        ReflectionTestUtils.setField(person, "id", 12L);
        when(personRepository.findById(12L)).thenReturn(Optional.of(person));
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(12L))
                .thenReturn(List.of());

        PersonResponse response = personService.getById(12L);

        assertThat(response.dateOfBirth()).isEqualTo(String.valueOf(dob.getYear()));
        assertThat(response.dateOfDeath()).isNull();
        assertThat(response.address()).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        assertThat(response.photos()).isEmpty();
        verify(personPhotoService, never()).findPhotosByPersonId(12L);
        verify(piiAuditLogger).logPersonAccess("READ", 12L);
    }

    @Test
    void getByIdDoesNotMaskDeceasedPersonForStandardUser() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "viewer",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_READ"))));
        Person ancestor = new Person(
                "Ancestor",
                LocalDate.of(1920, 4, 12),
                LocalDate.of(1998, 9, 1),
                "Denpasar",
                PersonSex.M,
                null,
                "Jl. Veteran 5");
        ReflectionTestUtils.setField(ancestor, "id", 15L);
        when(personRepository.findById(15L)).thenReturn(Optional.of(ancestor));
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(15L))
                .thenReturn(List.of());

        PersonResponse response = personService.getById(15L);

        assertThat(response.dateOfBirth()).isEqualTo("1920-04-12");
        assertThat(response.dateOfDeath()).isEqualTo(LocalDate.of(1998, 9, 1));
        assertThat(response.address()).isEqualTo("Jl. Veteran 5");
    }

    @Test
    void createRejectsDateOfDeathBeforeDateOfBirth() {
        CreatePersonRequest request = new CreatePersonRequest(
                "Invalid Dates",
                LocalDate.of(1990, 5, 10),
                LocalDate.of(1989, 5, 10),
                "Denpasar",
                PersonSex.M,
                null,
                null,
                null);

        assertThatThrownBy(() -> personService.create(request))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dateOfDeath");
    }

    @Test
    void updateRequiresPersonPiiWriteWhenModifyingPiiColumns() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "editor",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_WRITE"))));
        Person existing = new Person(
                "Old Name", LocalDate.of(1980, 1, 1), "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 20L);
        when(personRepository.findById(20L)).thenReturn(Optional.of(existing));

        UpdatePersonRequest changeAddress = new UpdatePersonRequest(
                "Old Name", LocalDate.of(1980, 1, 1), null, "Old City", PersonSex.M, "Old", "New St", null);
        assertThatThrownBy(() -> personService.update(20L, changeAddress))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        UpdatePersonRequest changeDob = new UpdatePersonRequest(
                "Old Name", LocalDate.of(1980, 2, 2), null, "Old City", PersonSex.M, "Old", "Old St", null);
        assertThatThrownBy(() -> personService.update(20L, changeDob))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        // Updating non-PII fields with unchanged dateOfBirth and address succeeds
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(20L))
                .thenReturn(List.of());
        UpdatePersonRequest nonPiiOnly = new UpdatePersonRequest(
                "Updated Name", LocalDate.of(1980, 1, 1), null, "New City", PersonSex.M, "New Alias", "Old St", null);
        PersonResponse updated = personService.update(20L, nonPiiOnly);
        assertThat(updated.fullName()).isEqualTo("Updated Name");
        assertThat(updated.placeOfBirth()).isEqualTo("New City");
    }

    @Test
    void updateAllowsPiiChangesWithPersonPiiWriteAuthority() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "pii_editor",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_WRITE"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_PII_WRITE"))));
        Person existing = new Person(
                "Old Name", LocalDate.of(1980, 1, 1), "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 21L);
        when(personRepository.findById(21L)).thenReturn(Optional.of(existing));
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(21L))
                .thenReturn(List.of());

        UpdatePersonRequest request = new UpdatePersonRequest(
                "Old Name", LocalDate.of(1981, 2, 3), null, "Old City", PersonSex.M, "Old", "New St", null);
        personService.update(21L, request);

        assertThat(existing.getDateOfBirth()).isEqualTo(LocalDate.of(1981, 2, 3));
        assertThat(existing.getAddress()).isEqualTo("New St");
    }

    @Test
    void searchWhitelistsSortFieldsUnlessCallerCanReadFullPii() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "viewer",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_READ"))));

        PersonSearchCriteria emptyCriteria = new PersonSearchCriteria(null, null);
        PageRequest sortByAddress = PageRequest.of(0, 10, Sort.by("address"));
        assertThatThrownBy(() -> personService.search(emptyCriteria, sortByAddress))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("address");

        PageRequest sortByDob = PageRequest.of(0, 10, Sort.by("dateOfBirth"));
        assertThatThrownBy(() -> personService.search(emptyCriteria, sortByDob))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dateOfBirth");

        when(personRepository.findAll(ArgumentMatchers.<Specification<Person>>any(), any(Pageable.class)))
                .thenReturn(Page.empty());
        personService.search(emptyCriteria, PageRequest.of(0, 10, Sort.by("fullName")));

        // Privileged caller with ACCESS_PERSON_PII_READ can sort by PII fields
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "pii_viewer",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_READ"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_PII_READ"))));
        personService.search(
                new PersonSearchCriteria(null, null), PageRequest.of(0, 10, Sort.by("dateOfBirth", "address")));
    }
}
