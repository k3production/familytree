package com.id.k3.familytree.person;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import java.time.LocalDate;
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

    @BeforeEach
    void setUp() {
        personRepository.save(new Person(
                "Ketut Pedungan Surata",
                LocalDate.of(1944, 1, 16),
                "Denpasar",
                PersonSex.M,
                "Surata_50%",
                "Jl. Veteran 1"));
        personRepository.save(new Person(
                "Etty Tjan Kim Kiok Nio",
                LocalDate.of(1949, 1, 31),
                "Singaraja",
                PersonSex.F,
                "Etty",
                "Jl. Veteran 1"));
    }

    @Test
    void searchesByAliasAndEscapesLikeWildcards() {
        PersonSearchCriteria wildcardCriteria = new PersonSearchCriteria(null, "50%");

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(wildcardCriteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getFullName()).isEqualTo("Ketut Pedungan Surata");
    }

    @Test
    void searchesByFullNameAndAliasCaseInsensitively() {
        PersonSearchCriteria criteria = new PersonSearchCriteria("kim kiok", "ETTY");

        Page<Person> matched = personRepository.findAll(
                PersonSpecifications.matchesCriteria(criteria), PageRequest.of(0, 10));

        assertThat(matched.getTotalElements()).isEqualTo(1);
        assertThat(matched.getContent().get(0).getPlaceOfBirth()).isEqualTo("Singaraja");
    }
}
