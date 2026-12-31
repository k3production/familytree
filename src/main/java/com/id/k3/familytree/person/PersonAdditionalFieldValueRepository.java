package com.id.k3.familytree.person;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for dynamic additional field values assigned to persons.
 */
public interface PersonAdditionalFieldValueRepository extends JpaRepository<PersonAdditionalFieldValue, Long> {

    @EntityGraph(attributePaths = "fieldDefinition")
    List<PersonAdditionalFieldValue> findByPersonIdOrderByFieldDefinitionNameAsc(Long personId);

    @EntityGraph(attributePaths = "fieldDefinition")
    List<PersonAdditionalFieldValue> findByPersonIdInOrderByPersonIdAscFieldDefinitionNameAsc(Collection<Long> personIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PersonAdditionalFieldValue v where v.person.id in (select p.id from Person p where p.familyId = :familyId)")
    int deleteByFamilyId(@Param("familyId") Long familyId);
}
