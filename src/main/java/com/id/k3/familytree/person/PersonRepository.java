package com.id.k3.familytree.person;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

/**
 * Repository for querying and persisting {@link Person} records scoped by family.
 */
public interface PersonRepository extends JpaRepository<Person, Long>, JpaSpecificationExecutor<Person> {

    Optional<Person> findByIdAndFamilyId(Long id, Long familyId);

    boolean existsByIdAndFamilyId(Long id, Long familyId);

    boolean existsByFamilyId(Long familyId);

    List<Person> findAllByIdInAndFamilyId(Collection<Long> ids, Long familyId);
}
