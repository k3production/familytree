package com.id.k3.familytree.person.service;

import com.id.k3.familytree.person.entity.Person;
import com.id.k3.familytree.person.entity.PersonSex;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@DataJpaTest
@Import({PersonService.class})
@Transactional
class PersonServiceTest {

    @Autowired
    PersonService personService;

    Person parent1;
    Person parent2;
    Person child1;
    Person child2;
    Person child2Spouse1;
    Person child2Grandchild1;
    Person child2Grandchild2;
    Person child2Grandchild3;


    List<Person> listOfPersons = new ArrayList<>();

    @BeforeEach
    void init() {
        parent1 = personService.createOrUpdatePerson(Person
                .builder().name("Ketut Pedungan Surata")
                .alias("Surata")
                .birthday(LocalDate.of(1944, 1, 16))
                .sex(PersonSex.findBySymbol("M")).build());

        parent2 = personService.createOrUpdatePerson(Person
                .builder().name("Etty Tjan Kim Kiok Nio")
                .alias("Etty")
                .birthday(LocalDate.of(1949, 1, 31))
                .sex(PersonSex.findBySymbol("F")).build());

        child1 = personService.createOrUpdatePerson(Person
                .builder().name("Putu Ady Oktasadwika")
                .alias("Ady")
                .birthday(LocalDate.of(1975, 10, 6))
                .sex(PersonSex.findBySymbol("M")).build());

        child2 = personService.createOrUpdatePerson(Person
                .builder().name("Made Diaz Dwiastamika")
                .alias("Diaz")
                .birthday(LocalDate.of(1983, 5, 28))
                .sex(PersonSex.findBySymbol("M")).build());

        child2Spouse1 = personService.createOrUpdatePerson(Person
                .builder()
                .name("Fajar Made Crisnanti Dewi").alias("Cris")
                .birthday(LocalDate.of(1986, 6, 7))
                .sex(PersonSex.findBySymbol("F")).build());

        child2Grandchild1 = personService.createOrUpdatePerson(Person
                .builder()
                .name("Widhi Putu Kiran Saputra").alias("Kiran")
                .birthday(LocalDate.of(2012, 12, 2))
                .sex(PersonSex.findBySymbol("M")).build());

        child2Grandchild2 = personService.createOrUpdatePerson(Person
                .builder()
                .name("Kania Made Meia Aditri").alias("Kania")
                .birthday(LocalDate.of(2015, 5, 23))
                .sex(PersonSex.findBySymbol("F")).build());

        child2Grandchild3 = personService.createOrUpdatePerson(Person
                .builder()
                .name("Kiara Nyoman Marselina").alias("Kiara")
                .birthday(LocalDate.of(2018, 3, 21))
                .sex(PersonSex.findBySymbol("F")).build());

    }

    @Test
    void addParentChildRelationAndSave() {

        personService.addParentChildRelation(parent1.getId(), child1.getId());
        personService.addParentChildRelation(parent2.getId(), child1.getId());
        personService.addParentChildRelation(parent1.getId(), child2.getId());
        personService.addParentChildRelation(parent2.getId(), child2.getId());
        personService.addParentChildRelation(child2.getId(), child2Grandchild1.getId());
        personService.addParentChildRelation(child2Spouse1.getId(), child2Grandchild1.getId());
        personService.addParentChildRelation(child2.getId(), child2Grandchild2.getId());
        personService.addParentChildRelation(child2Spouse1.getId(), child2Grandchild2.getId());
        personService.addParentChildRelation(child2.getId(), child2Grandchild3.getId());
        personService.addParentChildRelation(child2Spouse1.getId(), child2Grandchild3.getId());

        personService.addSpouseRelation(child2.getId(), child2Spouse1.getId());

        Set<Person> resultSet = personService.findPersonsByAlias("Diaz");
        Assertions.assertAll(
                () -> Assertions.assertNotNull(resultSet),
                () -> Assertions.assertEquals(1, resultSet.size())
        );

        Person resultFromSet = resultSet.stream().findFirst()
                .get();

        Assertions.assertAll(
                () -> Assertions.assertEquals("Made Diaz Dwiastamika", resultFromSet.getName()),
                () -> Assertions.assertEquals("Diaz", resultFromSet.getAlias()),
                () -> Assertions.assertEquals(PersonSex.MALE, resultFromSet.getSex()),
                () -> Assertions.assertNotNull(resultFromSet.getParentIds()),
                () -> Assertions.assertEquals(3, resultFromSet
                        .getChildrenIds().size()),
                () -> Assertions.assertNotNull(resultFromSet.getChildrenIds()),
                () -> Assertions.assertEquals(2, resultFromSet
                        .getParentIds().size())
        );

    }

//    @Test
//    void getSiblings() {
//
//        personService.addParentChildRelation(parent1, child1);
//        personService.addParentChildRelation(parent2, child1);
//        personService.addParentChildRelation(parent1, child2);
//        personService.addParentChildRelation(parent2, child2);
//        personService.addParentChildRelation(child2, child2Grandchild1);
//        personService.addParentChildRelation(child2Spouse1, child2Grandchild1);
//        personService.addParentChildRelation(child2, child2Grandchild2);
//        personService.addParentChildRelation(child2Spouse1, child2Grandchild2);
//        personService.addParentChildRelation(child2, child2Grandchild3);
//        personService.addParentChildRelation(child2Spouse1, child2Grandchild3);
//
//        personService.saveOrUpdateAll(listOfPersons);
//
//        Set<PersonEntity> resultSet = personService.getByName("Kiara Nyoman Marselina");
//        Assertions.assertEquals(1, resultSet.size());
//
//        PersonEntity resultFromSet = resultSet.stream()
//                .filter(x -> "Kiara Nyoman Marselina".equals(x.getName()))
//                .findFirst().orElse(new PersonEntity());
//
//        Set<PersonEntity> siblings = personService.getSiblingsForId(resultFromSet.getId());
//        Assertions.assertEquals(2, siblings.size());
//
//    }

}