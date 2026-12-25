package com.id.k3.familytree.family;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for persisting and querying {@link Family} tenants.
 */
public interface FamilyRepository extends JpaRepository<Family, Long> {

    boolean existsByNameIgnoreCase(String name);

    boolean existsByNameIgnoreCaseAndIdNot(String name, Long id);

    Page<Family> findById(Long id, Pageable pageable);
}
