package com.id.k3.familytree.person.entity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Set;

@Repository
public interface PersonRepository extends JpaRepository<Person, Long> {

    Set<Person> findByName(String name);
    Set<Person> findByAlias(String alias);
}
