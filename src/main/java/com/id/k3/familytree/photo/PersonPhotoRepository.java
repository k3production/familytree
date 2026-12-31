package com.id.k3.familytree.photo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for managing {@link PersonPhoto} metadata records.
 */
public interface PersonPhotoRepository extends JpaRepository<PersonPhoto, Long> {

    Optional<PersonPhoto> findByPersonId(Long personId);

    List<PersonPhoto> findByPersonIdOrderByPrimaryDescCreatedAtAscIdAsc(Long personId);

    List<PersonPhoto> findByPersonIdInOrderByPersonIdAscPrimaryDescCreatedAtAscIdAsc(Collection<Long> personIds);

    Optional<PersonPhoto> findByIdAndPersonId(Long id, Long personId);

    Optional<PersonPhoto> findByIdAndPersonIdAndPersonFamilyId(Long id, Long personId, Long familyId);

    boolean existsByPersonId(Long personId);

    @Query("select p.storageKey from PersonPhoto p where p.person.familyId = :familyId")
    List<String> findStorageKeysByFamilyId(@Param("familyId") Long familyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from PersonPhoto p where p.person.id in (select person.id from Person person where person.familyId = :familyId)")
    int deleteByFamilyId(@Param("familyId") Long familyId);
}
