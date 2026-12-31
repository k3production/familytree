package com.id.k3.familytree.additionalfield;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for managing global and family-scoped additional field definitions.
 */
public interface AdditionalFieldDefinitionRepository
        extends JpaRepository<AdditionalFieldDefinition, Long> {

    boolean existsByFamilyId(Long familyId);

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndFamilyIdIsNull(String name);

    boolean existsByNameIgnoreCaseAndFamilyId(String name, Long familyId);

    List<AdditionalFieldDefinition> findByFamilyIdIsNullOrderByNameAsc();

    @Query("""
            select d from AdditionalFieldDefinition d
            where d.familyId is null or d.familyId = :familyId
            order by d.name asc
            """)
    List<AdditionalFieldDefinition> findVisibleForFamily(@Param("familyId") Long familyId);

    @Query("""
            select d from AdditionalFieldDefinition d
            where d.id = :id and (d.familyId is null or d.familyId = :familyId)
            """)
    Optional<AdditionalFieldDefinition> findByIdVisibleForFamily(
            @Param("id") Long id, @Param("familyId") Long familyId);

    @Query("""
            select d from AdditionalFieldDefinition d
            where lower(d.name) = lower(:name) and (d.familyId is null or d.familyId = :familyId)
            """)
    Optional<AdditionalFieldDefinition> findByNameIgnoreCaseVisibleForFamily(
            @Param("name") String name, @Param("familyId") Long familyId);

    @Query("""
            select d from AdditionalFieldDefinition d
            where lower(d.name) in :lowerNames and (d.familyId is null or d.familyId = :familyId)
            """)
    List<AdditionalFieldDefinition> findByLowerNameInVisibleForFamily(
            @Param("lowerNames") Collection<String> lowerNames, @Param("familyId") Long familyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from AdditionalFieldDefinition d where d.familyId = :familyId")
    int deleteByFamilyId(@Param("familyId") Long familyId);
}
