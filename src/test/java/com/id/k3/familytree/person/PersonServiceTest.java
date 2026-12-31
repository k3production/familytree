package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.approval.ApprovalPolicyService;
import com.id.k3.familytree.approval.ChangeRequestStatus;
import com.id.k3.familytree.approval.ChangeRequestSubmissionService;
import com.id.k3.familytree.approval.ChangeRequestType;
import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdateOwnPrivacyRequest;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.security.PiiMaskingService;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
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
    private ParentChildRelationshipRepository parentChildRelationshipRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRelationshipRepository;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private ApprovalPolicyService approvalPolicyService;

    @Mock
    private ChangeRequestSubmissionService changeRequestSubmissionService;

    private PersonService personService;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        lenient().when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        lenient().when(approvalPolicyService.requiresApprovalForPersonMutation(any())).thenReturn(false);
        PersonMapper personMapper = Mappers.getMapper(PersonMapper.class);
        personService = new PersonService(
                personRepository,
                additionalFieldValueRepository,
                additionalFieldDefinitionRepository,
                personPhotoService,
                personMapper,
                new PiiMaskingService(parentChildRelationshipRepository, partnershipRelationshipRepository),
                piiAuditLogger,
                familyContextService,
                approvalPolicyService,
                changeRequestSubmissionService);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createPersistsNormalizedPersonAndTypedAdditionalFields() {
        CreatePersonRequest request = new CreatePersonRequest(
                "  Ketut Pedungan Surata  ",
                "1944-01-16",
                null,
                "  Denpasar  ",
                PersonSex.M,
                "  ",
                "  Jl. Merdeka 10  ",
                null,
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
        when(additionalFieldDefinitionRepository.findByLowerNameInVisibleForFamily(anyCollection(), eq(1L)))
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
                "1983-05-28",
                null,
                "Denpasar",
                PersonSex.M,
                "Diaz",
                null,
                null,
                Map.of("unknown_key", "abc"));

        when(personRepository.save(any(Person.class))).thenAnswer(invocation -> {
            Person saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 2L);
            return saved;
        });
        when(additionalFieldDefinitionRepository.findByLowerNameInVisibleForFamily(anyCollection(), eq(1L)))
                .thenReturn(List.of());

        assertThatThrownBy(() -> personService.create(request))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("unknown_key");
    }

    @Test
    void getByIdThrowsNotFoundWhenMissing() {
        when(personRepository.findByIdAndFamilyId(99L, 1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> personService.getById(99L))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("99");
    }

    @Test
    void searchBatchLoadsAdditionalFieldsForPagedResults() {
        Person p1 = new Person("Person One", "1980-01-01", "Jakarta", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p1, "id", 1L);
        Person p2 = new Person("Person Two", "1982-02-02", "Bandung", PersonSex.F, null, null);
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
        Person existing = new Person("Old Name", "1980-01-01", "Old City", PersonSex.M, "Old", "Old St");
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
                "1981-03-04",
                null,
                "New City",
                PersonSex.F,
                null,
                "New St",
                null,
                Map.of("occupation", "Architect", "anniversary", "2010-06-15"));

        when(personRepository.findByIdAndFamilyId(5L, 1L)).thenReturn(Optional.of(existing));
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(5L))
                .thenReturn(List.of(existingOccupation, existingHobby));
        when(additionalFieldDefinitionRepository.findByLowerNameInVisibleForFamily(anyCollection(), eq(1L)))
                .thenReturn(List.of(occupationDef, anniversaryDef));
        when(additionalFieldValueRepository.saveAll(anyCollection()))
                .thenAnswer(invocation -> invocation.getArgument(0));

        MutationOutcome<PersonResponse> outcome = personService.update(5L, request);
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PersonResponse response = ((MutationOutcome.Applied<PersonResponse>) outcome).result();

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
        Person p7 = new Person("Seven", "1980-01-01", "Bali", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p7, "id", 7L);
        when(personRepository.findByIdAndFamilyId(7L, 1L)).thenReturn(Optional.of(p7));
        when(personRepository.findByIdAndFamilyId(8L, 1L)).thenReturn(Optional.empty());

        MutationOutcome<Void> outcome = personService.delete(7L);
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        verify(personPhotoService).scheduleCleanupForPerson(7L);
        verify(personRepository).deleteById(7L);

        assertThatThrownBy(() -> personService.delete(8L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(personPhotoService, never()).scheduleCleanupForPerson(8L);
        verify(personRepository, never()).deleteById(8L);
    }

    @Test
    void updateQueuesChangeRequestWhenApprovalIsRequired() {
        Person existing = new Person("Old Name", "1980-01-01", "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 55L);
        UpdatePersonRequest request = new UpdatePersonRequest(
                "New Name", "1980-01-01", null, "New City", PersonSex.M, "Old", "Old St", null, null);
        ChangeRequestResponse pendingCr = new ChangeRequestResponse(
                900L, 1L, ChangeRequestType.PERSON_UPDATE, ChangeRequestStatus.PENDING,
                55L, null, 55L, null, null, 2L, "user1", null, null, null, java.time.Instant.now(), null);

        when(personRepository.findByIdAndFamilyId(55L, 1L)).thenReturn(Optional.of(existing));
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(55L)).thenReturn(List.of());
        when(approvalPolicyService.requiresApprovalForPersonMutation(existing)).thenReturn(true);
        when(changeRequestSubmissionService.submit(ChangeRequestType.PERSON_UPDATE, 55L, null, 55L, request))
                .thenReturn(pendingCr);

        MutationOutcome<PersonResponse> outcome = personService.update(55L, request);

        assertThat(outcome).isEqualTo(MutationOutcome.pending(pendingCr));
        verify(personRepository, never()).save(any());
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
                "Ketut Surata", dob.toString(), "Denpasar", PersonSex.M, "Surata", "Jl. Merdeka 10");
        ReflectionTestUtils.setField(person, "id", 12L);
        when(personRepository.findByIdAndFamilyId(12L, 1L)).thenReturn(Optional.of(person));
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
                "1920-04-12",
                "1998-09-01",
                "Denpasar",
                PersonSex.M,
                null,
                "Jl. Veteran 5");
        ReflectionTestUtils.setField(ancestor, "id", 15L);
        when(personRepository.findByIdAndFamilyId(15L, 1L)).thenReturn(Optional.of(ancestor));
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(15L))
                .thenReturn(List.of());

        PersonResponse response = personService.getById(15L);

        assertThat(response.dateOfBirth()).isEqualTo("1920-04-12");
        assertThat(response.dateOfDeath()).isEqualTo("1998-09-01");
        assertThat(response.address()).isEqualTo("Jl. Veteran 5");
    }

    @Test
    void createRejectsDateOfDeathBeforeDateOfBirth() {
        CreatePersonRequest request = new CreatePersonRequest(
                "Invalid Dates",
                "1990-05-10",
                "1989-05-10",
                "Denpasar",
                PersonSex.M,
                null,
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
                "Old Name", "1980-01-01", "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 20L);
        when(personRepository.findByIdAndFamilyId(20L, 1L)).thenReturn(Optional.of(existing));

        UpdatePersonRequest changeAddress = new UpdatePersonRequest(
                "Old Name", "1980-01-01", null, "Old City", PersonSex.M, "Old", "New St", null, null);
        assertThatThrownBy(() -> personService.update(20L, changeAddress))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        UpdatePersonRequest changeDob = new UpdatePersonRequest(
                "Old Name", "1980-02-02", null, "Old City", PersonSex.M, "Old", "Old St", null, null);
        assertThatThrownBy(() -> personService.update(20L, changeDob))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        UpdatePersonRequest changeDod = new UpdatePersonRequest(
                "Old Name", "1980-01-01", "2020-01-01", "Old City", PersonSex.M, "Old", "Old St", null, null);
        assertThatThrownBy(() -> personService.update(20L, changeDod))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        UpdatePersonRequest changeVisibility = new UpdatePersonRequest(
                "Old Name",
                "1980-01-01",
                null,
                "Old City",
                PersonSex.M,
                "Old",
                "Old St",
                PiiVisibility.UNMASKED_TO_ALL,
                null);
        assertThatThrownBy(() -> personService.update(20L, changeVisibility))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        // Updating non-PII fields with unchanged dateOfBirth, dateOfDeath, address, and piiVisibility succeeds
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(20L))
                .thenReturn(List.of());
        UpdatePersonRequest nonPiiOnly = new UpdatePersonRequest(
                "Updated Name",
                "1980-01-01",
                null,
                "New City",
                PersonSex.M,
                "New Alias",
                "Old St",
                PiiVisibility.MASKED,
                null);
        MutationOutcome<PersonResponse> outcome = personService.update(20L, nonPiiOnly);
        assertThat(outcome).isInstanceOf(MutationOutcome.Applied.class);
        PersonResponse updated = ((MutationOutcome.Applied<PersonResponse>) outcome).result();
        assertThat(updated.fullName()).isEqualTo("Updated Name");
        assertThat(updated.placeOfBirth()).isEqualTo("New City");
    }

    @Test
    void updateRequiresPersonPiiWriteWhenModifyingSensitiveAdditionalField() {
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        "editor",
                        "n/a",
                        List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ACCESS_PERSON_WRITE"))));
        Person existing = new Person(
                "Old Name", "1980-01-01", "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 25L);

        AdditionalFieldDefinition phoneDef =
                new AdditionalFieldDefinition("phone", "Phone Number", AdditionalFieldType.STRING, true);
        ReflectionTestUtils.setField(phoneDef, "id", 10L);
        PersonAdditionalFieldValue existingPhone = new PersonAdditionalFieldValue(existing, phoneDef, "555-0100");

        when(personRepository.findByIdAndFamilyId(25L, 1L)).thenReturn(Optional.of(existing));
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(25L))
                .thenReturn(List.of(existingPhone));
        when(additionalFieldDefinitionRepository.findByLowerNameInVisibleForFamily(anyCollection(), eq(1L)))
                .thenReturn(List.of(phoneDef));

        UpdatePersonRequest changeSensitive = new UpdatePersonRequest(
                "Old Name", "1980-01-01", null, "Old City", PersonSex.M, "Old", "Old St", null, Map.of("phone", "555-9999"));
        assertThatThrownBy(() -> personService.update(25L, changeSensitive))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");

        UpdatePersonRequest removeSensitive = new UpdatePersonRequest(
                "Old Name", "1980-01-01", null, "Old City", PersonSex.M, "Old", "Old St", null, Map.of());
        assertThatThrownBy(() -> personService.update(25L, removeSensitive))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("ACCESS_PERSON_PII_WRITE");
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
                "Old Name", "1980-01-01", "Old City", PersonSex.M, "Old", "Old St");
        ReflectionTestUtils.setField(existing, "id", 21L);
        when(personRepository.findByIdAndFamilyId(21L, 1L)).thenReturn(Optional.of(existing));
        when(personRepository.save(existing)).thenReturn(existing);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(21L))
                .thenReturn(List.of());

        UpdatePersonRequest request = new UpdatePersonRequest(
                "Old Name", "1981-02-03", null, "Old City", PersonSex.M, "Old", "New St", null, null);
        personService.update(21L, request);

        assertThat(existing.getDateOfBirth()).isEqualTo("1981-02-03");
        assertThat(existing.getAddress()).isEqualTo("New St");
    }

    @Test
    void createAllowsOptionalBirthFieldsAndYearOnlyDateOfBirth() {
        when(personRepository.save(any(Person.class))).thenAnswer(invocation -> {
            Person saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 30L);
            return saved;
        });

        CreatePersonRequest minimal = new CreatePersonRequest(
                "Unknown Birth Info", "   ", null, "   ", null, null, null, null, null);
        PersonResponse minimalResponse = personService.create(minimal);
        assertThat(minimalResponse.dateOfBirth()).isNull();
        assertThat(minimalResponse.placeOfBirth()).isNull();
        assertThat(minimalResponse.piiVisibility()).isEqualTo(PiiVisibility.MASKED);

        CreatePersonRequest yearOnly = new CreatePersonRequest(
                "Year Only Ancestor", " 1944 ", " 1998 ", null, null, null, null, null, null);
        PersonResponse yearOnlyResponse = personService.create(yearOnly);
        assertThat(yearOnlyResponse.dateOfBirth()).isEqualTo("1944");
        assertThat(yearOnlyResponse.dateOfDeath()).isEqualTo("1998");
        assertThat(yearOnlyResponse.placeOfBirth()).isNull();

        CreatePersonRequest sameYear = new CreatePersonRequest(
                "Same Year Ancestor", "1944-06-15", "1944", null, null, null, null, null, null);
        PersonResponse sameYearResponse = personService.create(sameYear);
        assertThat(sameYearResponse.dateOfBirth()).isEqualTo("1944-06-15");
        assertThat(sameYearResponse.dateOfDeath()).isEqualTo("1944");
    }

    @Test
    void createRejectsInvalidOrFutureBirthDateAndDeathBeforeBirthYear() {
        CreatePersonRequest invalidFormat = new CreatePersonRequest(
                "Invalid Format", "1990-02-30", null, null, null, null, null, null, null);
        assertThatThrownBy(() -> personService.create(invalidFormat))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("yyyy-MM-dd, yyyy, or yyyy~");

        CreatePersonRequest futureYear = new CreatePersonRequest(
                "Future Year", "2999", null, null, null, null, null, null, null);
        assertThatThrownBy(() -> personService.create(futureYear))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("future");

        CreatePersonRequest futureDeathYear = new CreatePersonRequest(
                "Future Death Year", "1944", "2999", null, null, null, null, null, null);
        assertThatThrownBy(() -> personService.create(futureDeathYear))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("future");

        CreatePersonRequest deathBeforeBirthYear = new CreatePersonRequest(
                "Death Before Birth Year", "1944", "1943-12-31", null, null, null, null, null, null);
        assertThatThrownBy(() -> personService.create(deathBeforeBirthYear))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dateOfDeath");

        CreatePersonRequest deathYearBeforeBirthDate = new CreatePersonRequest(
                "Death Year Before Birth Date", "1944-06-15", "1943", null, null, null, null, null, null);
        assertThatThrownBy(() -> personService.create(deathYearBeforeBirthDate))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dateOfDeath");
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

    @Test
    void updateOwnPrivacyUpdatesLinkedPersonAndRejectsUnlinkedUser() {
        Family family = new Family("Test Family", null);
        ReflectionTestUtils.setField(family, "id", 1L);

        AppUser unlinked = new AppUser("unlinked", "hash", "Unlinked", null, false, true);
        ReflectionTestUtils.setField(unlinked, "id", 100L);
        FamilyMembership unlinkedMembership =
                new FamilyMembership(unlinked, family, FamilyRole.USER, null, Map.of());
        AppUserDetails unlinkedDetails = AppUserDetails.forMembership(unlinked, unlinkedMembership);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        unlinkedDetails, "n/a", unlinkedDetails.getAuthorities()));

        assertThatThrownBy(() -> personService.updateOwnPrivacy(
                        new UpdateOwnPrivacyRequest(PiiVisibility.UNMASKED_TO_PARENTS)))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("not linked");

        AppUser linked = new AppUser("linked", "hash", "Linked", null, false, true);
        ReflectionTestUtils.setField(linked, "id", 101L);
        FamilyMembership linkedMembership =
                new FamilyMembership(linked, family, FamilyRole.USER, 42L, Map.of());
        AppUserDetails linkedDetails = AppUserDetails.forMembership(linked, linkedMembership);
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                        linkedDetails, "n/a", linkedDetails.getAuthorities()));

        Person person = new Person("Spouse Person", "1990-05-10", "Denpasar", PersonSex.F, null, "Jl. Raya 1");
        ReflectionTestUtils.setField(person, "id", 42L);
        when(personRepository.findByIdAndFamilyId(42L, 1L)).thenReturn(Optional.of(person));
        when(personRepository.save(person)).thenReturn(person);
        when(additionalFieldValueRepository.findByPersonIdOrderByFieldDefinitionNameAsc(42L)).thenReturn(List.of());
        when(parentChildRelationshipRepository.findParentIdsByChildIdIn(anyCollection())).thenReturn(List.of());
        when(parentChildRelationshipRepository.findChildIdsByParentIdIn(anyCollection())).thenReturn(List.of());
        when(partnershipRelationshipRepository.findSpouseVisibilityByPersonIdsAndStatus(anyCollection(), any()))
                .thenReturn(List.of());

        PersonResponse updated = personService.updateOwnPrivacy(
                new UpdateOwnPrivacyRequest(PiiVisibility.UNMASKED_TO_PARENTS));

        assertThat(updated.piiVisibility()).isEqualTo(PiiVisibility.UNMASKED_TO_PARENTS);
        assertThat(updated.dateOfBirth()).isEqualTo("1990-05-10");
        assertThat(updated.address()).isEqualTo("Jl. Raya 1");
        verify(piiAuditLogger).logPersonAccess("UPDATE_PRIVACY", 42L);
    }

    @Test
    void createSupportsAndValidatesApproximateYearDates() {
        CreatePersonRequest validApprox = new CreatePersonRequest(
                "Circa Ancestor", " 1895~ ", "1970~", "Bali", PersonSex.M, null, null, null, Map.of());
        when(personRepository.save(any(Person.class))).thenAnswer(invocation -> {
            Person saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 50L);
            return saved;
        });

        PersonResponse response = personService.create(validApprox);
        assertThat(response.dateOfBirth()).isEqualTo("1895~");
        assertThat(response.dateOfDeath()).isEqualTo("1970~");

        CreatePersonRequest deathBeforeBirth = new CreatePersonRequest(
                "Bad Order", "1950~", "1949~", null, null, null, null, null, Map.of());
        assertThatThrownBy(() -> personService.create(deathBeforeBirth))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("dateOfDeath must not be before dateOfBirth");

        CreatePersonRequest futureApprox = new CreatePersonRequest(
                "Future Person", "2999~", null, null, null, null, null, null, Map.of());
        assertThatThrownBy(() -> personService.create(futureApprox))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("Date of birth cannot be in the future");
    }
}
