package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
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
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PersonServiceTest {

    @Mock
    private PersonRepository personRepository;

    @Mock
    private PersonAdditionalFieldValueRepository additionalFieldValueRepository;

    @Mock
    private AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;

    private PersonService personService;

    @BeforeEach
    void setUp() {
        PersonMapper personMapper = Mappers.getMapper(PersonMapper.class);
        personService = new PersonService(
                personRepository, additionalFieldValueRepository, additionalFieldDefinitionRepository, personMapper);
    }

    @Test
    void createPersistsNormalizedPersonAndTypedAdditionalFields() {
        CreatePersonRequest request = new CreatePersonRequest(
                "  Ketut Pedungan Surata  ",
                LocalDate.of(1944, 1, 16),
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
    void searchRejectsInvertedDateRange() {
        PersonSearchCriteria criteria = new PersonSearchCriteria(
                null,
                null,
                null,
                null,
                null,
                null,
                LocalDate.of(2000, 1, 1),
                LocalDate.of(1990, 1, 1),
                null,
                null);

        assertThatThrownBy(() -> personService.search(criteria, PageRequest.of(0, 20)))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("bornFrom");
        verify(personRepository, never()).findAll(any(Specification.class), any(Pageable.class));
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
        when(personRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(page);
        when(additionalFieldValueRepository.findByPersonIdInOrderByPersonIdAscFieldDefinitionNameAsc(List.of(1L, 2L)))
                .thenReturn(List.of(v1));

        Page<PersonResponse> result = personService.search(
                new PersonSearchCriteria("Person", null, null, null, null, null, null, null, null, null),
                PageRequest.of(0, 10));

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
    void deleteRemovesExistingAndThrowsWhenMissing() {
        when(personRepository.existsById(eq(7L))).thenReturn(true);
        when(personRepository.existsById(eq(8L))).thenReturn(false);

        personService.delete(7L);
        verify(personRepository).deleteById(7L);

        assertThatThrownBy(() -> personService.delete(8L))
                .isInstanceOf(ResourceNotFoundException.class);
        verify(personRepository, never()).deleteById(8L);
    }

    @Test
    void searchPassesCriteriaToRepository() {
        when(personRepository.findAll(any(Specification.class), any(Pageable.class))).thenReturn(Page.empty());

        PersonSearchCriteria criteria = new PersonSearchCriteria(
                "Surata", null, "Bali", null, PersonSex.M, null, null, null, null, null);
        PageRequest pageable = PageRequest.of(0, 5);

        Page<PersonResponse> empty = personService.search(criteria, pageable);
        assertThat(empty.getContent()).isEmpty();

        ArgumentCaptor<Pageable> pageableCaptor = ArgumentCaptor.forClass(Pageable.class);
        verify(personRepository).findAll(any(Specification.class), pageableCaptor.capture());
        assertThat(pageableCaptor.getValue().getPageSize()).isEqualTo(5);
    }
}
