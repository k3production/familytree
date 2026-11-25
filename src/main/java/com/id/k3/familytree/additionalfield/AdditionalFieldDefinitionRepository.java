package com.id.k3.familytree.additionalfield;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for managing user-defined additional field definitions.
 */
public interface AdditionalFieldDefinitionRepository
        extends JpaRepository<AdditionalFieldDefinition, Long> {

    boolean existsByNameIgnoreCase(String name);

    Optional<AdditionalFieldDefinition> findByNameIgnoreCase(String name);

    List<AdditionalFieldDefinition> findByNameInIgnoreCase(Collection<String> names);
}
