package com.id.k3.familytree.relationship;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for parent-child familial relationships.
 */
public interface ParentChildRelationshipRepository extends JpaRepository<ParentChildRelationship, Long> {

    boolean existsByParentIdAndChildId(Long parentId, Long childId);

    boolean existsByParentIdOrChildId(Long parentId, Long childId);

    Optional<ParentChildRelationship> findByIdAndParentFamilyId(Long id, Long familyId);

    @Query("""
            select r from ParentChildRelationship r
            join fetch r.parent
            join fetch r.child
            where r.child.id = :childId
            order by r.parent.id
            """)
    List<ParentChildRelationship> findByChildIdWithPersons(@Param("childId") Long childId);

    @Query("""
            select r from ParentChildRelationship r
            join fetch r.parent
            join fetch r.child
            where r.parent.id = :parentId
            order by r.child.id
            """)
    List<ParentChildRelationship> findByParentIdWithPersons(@Param("parentId") Long parentId);

    @Query("select r.parent.id from ParentChildRelationship r where r.child.id in :childIds")
    List<Long> findParentIdsByChildIdIn(@Param("childIds") Collection<Long> childIds);

    @Query("select r.child.id from ParentChildRelationship r where r.parent.id in :parentIds")
    List<Long> findChildIdsByParentIdIn(@Param("parentIds") Collection<Long> parentIds);

    @Query("select distinct r.child.id from ParentChildRelationship r where r.parent.id in :parentIds and r.child.id <> :excludeChildId")
    List<Long> findSiblingIds(@Param("parentIds") Collection<Long> parentIds, @Param("excludeChildId") Long excludeChildId);

    @Query("""
            select r from ParentChildRelationship r
            join fetch r.parent
            join fetch r.child
            where r.child.id in :childIds
            order by r.parent.id, r.child.id
            """)
    List<ParentChildRelationship> findByChildIdInWithPersons(@Param("childIds") Collection<Long> childIds);

    @Query("""
            select r from ParentChildRelationship r
            join fetch r.parent
            join fetch r.child
            where r.parent.id in :parentIds
            order by r.parent.id, r.child.id
            """)
    List<ParentChildRelationship> findByParentIdInWithPersons(@Param("parentIds") Collection<Long> parentIds);

    @Query("""
            select r from ParentChildRelationship r
            join fetch r.parent
            join fetch r.child
            where r.parent.id in :personIds and r.child.id in :personIds
            order by r.parent.id, r.child.id
            """)
    List<ParentChildRelationship> findEdgesWithinPersonIds(@Param("personIds") Collection<Long> personIds);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            delete from ParentChildRelationship r
            where r.parent.id in (select p.id from Person p where p.familyId = :familyId)
               or r.child.id in (select p.id from Person p where p.familyId = :familyId)
            """)
    int deleteByFamilyId(@Param("familyId") Long familyId);
}
