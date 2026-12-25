package com.id.k3.familytree.user;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Repository for {@link AppUser} account persistence.
 */
public interface AppUserRepository extends JpaRepository<AppUser, Long> {

    Optional<AppUser> findByUsernameIgnoreCase(String username);

    boolean existsByUsernameIgnoreCase(String username);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCaseAndIdNot(String email, Long id);

    long countByGlobalAdminTrueAndEnabledTrue();

    boolean existsByGlobalAdminTrue();

    @Query("""
            select u from AppUser u
            where exists (
                select 1 from FamilyMembership m
                where m.user.id = u.id and m.family.id = :familyId
            )
            """)
    Page<AppUser> findAllByFamilyId(@Param("familyId") Long familyId, Pageable pageable);
}
