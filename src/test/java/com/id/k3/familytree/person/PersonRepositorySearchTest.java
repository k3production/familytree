package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinition;
import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

@DataJpaTest
class PersonRepositorySearchTest {

    @Autowired
    private PersonRepository personRepository;

    @Autowired
    private AdditionalFieldDefinitionRepository fieldDefinitionRepository;

    @Autowired
    private PersonAdditionalFieldValueRepository fieldValueRepository;

    @BeforeEach
    void setUp() {
        Person surata = personRepository.save(new Person(
                "Ketut Pedungan Surata",
                LocalDate.of(1944, 1, 16),
                "Denpasar",
                PersonSex.M,
                "Surata_50%",
                "Jl. Veteran 1"));
        Person etty = personRepository.save(new Person(
                "Etty Tjan Kim Kiok Nio",
                LocalDate.of(1949, 1, 31),
                "Singaraja",
                PersonSex.F,
                "Etty",
                "Jl. Veteran 1"));

        AdditionalFieldDefinition occupation = fieldDefinitionRepository.save(
                new AdditionalFieldDefinition("occupation", "Occupation", AdditionalFieldType.STRING));
        AdditionalFieldDefinition birthOrder = fieldDefinitionRepository.save(
                new AdditionalFieldDefinition("birth_order", "Birth Order", AdditionalFieldType.NUMBER));

        fieldValueRepository.saveAll(List.of(
                new PersonAdditionalFieldValue(surata, occupation, "Civil Engineer"),
                new PersonAdditionalFieldValue(surata, birthOrder, "1"),
                new PersonAdditionalFieldValue(etty, occupation, "Midwife")));
    }

    @Test
    void searchesByTextAndEscapesLikeWildcards() {
        PersonSearchCriteria wildcardCriteria = new PersonSearchCriteria(
                null, "50%", null, null, null, null, null, null, null, null);

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(wildcardCriteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getFullName()).isEqualTo("Ketut Pedungan Surata");
    }

    @Test
    void searchesByDateRangeAndAdditionalFieldSubquery() {
        PersonSearchCriteria criteria = new PersonSearchCriteria(
                null,
                null,
                null,
                "veteran",
                null,
                null,
                LocalDate.of(1940, 1, 1),
                LocalDate.of(1950, 12, 31),
                "occupation",
                "engineer");

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(criteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getPlaceOfBirth()).isEqualTo("Denpasar");
    }
}
