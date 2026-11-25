package com.id.k3.familytree.person;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for dynamic additional field values assigned to persons.
 */
public interface PersonAdditionalFieldValueRepository extends JpaRepository<PersonAdditionalFieldValue, Long> {

    @EntityGraph(attributePaths = "fieldDefinition")
    List<PersonAdditionalFieldValue> findByPersonIdOrderByFieldDefinitionNameAsc(Long personId);

    @EntityGraph(attributePaths = "fieldDefinition")
    List<PersonAdditionalFieldValue> findByPersonIdInOrderByPersonIdAscFieldDefinitionNameAsc(Collection<Long> personIds);
}
