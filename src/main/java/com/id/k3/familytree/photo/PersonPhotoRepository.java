package com.id.k3.familytree.photo;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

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
}
