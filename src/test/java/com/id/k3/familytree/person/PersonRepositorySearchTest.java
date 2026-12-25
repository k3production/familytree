package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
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
    private FamilyRepository familyRepository;

    private Long familyAId;
    private Long familyBId;

    @BeforeEach
    void setUp() {
        familyAId = familyRepository.save(new Family("Family A", null)).getId();
        familyBId = familyRepository.save(new Family("Family B", null)).getId();

        personRepository.save(new Person(
                familyAId,
                "Ketut Pedungan Surata",
                "1944-01-16",
                null,
                "Denpasar",
                PersonSex.M,
                "Surata_50%",
                "Jl. Veteran 1",
                PiiVisibility.MASKED));
        personRepository.save(new Person(
                familyAId,
                "Etty Tjan Kim Kiok Nio",
                "1949-01-31",
                null,
                "Singaraja",
                PersonSex.F,
                "Etty",
                "Jl. Veteran 1",
                PiiVisibility.MASKED));
        personRepository.save(new Person(
                familyBId,
                "Etty Other Family",
                "1955-01-01",
                null,
                "Jakarta",
                PersonSex.F,
                "Etty",
                "Jl. Sudirman 1",
                PiiVisibility.MASKED));
    }

    @Test
    void searchesByAliasAndEscapesLikeWildcards() {
        PersonSearchCriteria wildcardCriteria = new PersonSearchCriteria(null, "50%");

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(familyAId, wildcardCriteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getFullName()).isEqualTo("Ketut Pedungan Surata");
    }

    @Test
    void searchesByFullNameAndAliasCaseInsensitivelyAndScopesByFamily() {
        PersonSearchCriteria criteria = new PersonSearchCriteria("kim kiok", "ETTY");

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(familyAId, criteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getPlaceOfBirth()).isEqualTo("Singaraja");

        Page<Person> familyBOnly = personRepository.findAll(
                PersonSpecifications.matchesCriteria(familyBId, new PersonSearchCriteria(null, "ETTY")),
                PageRequest.of(0, 10));
        assertThat(familyBOnly.getTotalElements()).isEqualTo(1);
        assertThat(familyBOnly.getContent().get(0).getFullName()).isEqualTo("Etty Other Family");
    }
}
