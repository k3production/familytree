package com.id.k3.familytree.person.service;

import com.id.k3.familytree.person.entity.Person;
import com.id.k3.familytree.person.entity.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class PersonService {

    private final PersonRepository personRepository;

    public Person createOrUpdatePerson(Person person) {
        return personRepository.save(person);
    }

    public void addParentChildRelation(Long parentId, Long childId) {

        Person parent = personRepository.findById(parentId).orElseThrow();
        Person child = personRepository.findById(childId).orElseThrow();

        child.getParents().add(parent);
        parent.getChildren().add(child);
        createOrUpdatePerson(parent);
        createOrUpdatePerson(child);
    }

    public void addSpouseRelation(Long personId, Long spouseId) {

        Person person = personRepository.findById(personId).orElseThrow();
        Person spouse = personRepository.findById(spouseId).orElseThrow();

        person.getSpouses().add(spouse);
        spouse.getSpouses().add(person);
        createOrUpdatePerson(person);
        createOrUpdatePerson(spouse);
    }

    public void saveAll(List<Person> persons) {
        personRepository.saveAll(persons);
    }

    public Set<Person> findPersonsByAlias(String alias) {
        return personRepository.findByAlias(alias).stream()
                .map(this::setParentsAndChildrenIds)
                .collect(Collectors.toSet());
    }

    public Set<Person> findPersonsByName(String name) {
        return personRepository.findByName(name).stream()
                .map(this::setParentsAndChildrenIds)
                .collect(Collectors.toSet());
    }


    public Set<Person> getSiblingsForId(Long id) {

        Person personToSearch = personRepository.findById(id)
                .orElseThrow();

        Set<Person> allChildrenOfParents = new HashSet<>();
        for (Person parent : personToSearch.getParents()) {
            allChildrenOfParents.addAll(parent.getChildren());
        }
        return allChildrenOfParents.stream()
                .filter(x -> x.getId() != id)
                .collect(Collectors.toSet());
    }

    private Person setParentsAndChildrenIds(Person person) {
        person.setParentIds(person.getParents().stream()
                .map(Person::getId).collect(Collectors.toSet()));
        person.setChildrenIds(person.getChildren().stream()
                .map(Person::getId).collect(Collectors.toSet()));
        return person;
    }

}
