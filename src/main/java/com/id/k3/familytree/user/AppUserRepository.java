package com.id.k3.familytree.user;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Repository for {@link AppUser} persistence and authority-eager lookups.
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    @EntityGraph(attributePaths = "controllerAccess")
    Optional<AppUser> findByUsernameIgnoreCase(String username);

    @EntityGraph(attributePaths = "controllerAccess")
    Optional<AppUser> findWithAccessById(Long id);

    @Override
    @EntityGraph(attributePaths = "controllerAccess")
    Page<AppUser> findAll(Pageable pageable);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByRoleAndEnabledTrue(UserRole role);

    boolean existsByRole(UserRole role);
}
