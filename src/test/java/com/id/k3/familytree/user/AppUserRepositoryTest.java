package com.id.k3.familytree.user;

import static org.assertj.core.api.Assertions.assertThat;

import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;

@DataJpaTest
class AppUserRepositoryTest {

    @Autowired
    private AppUserRepository userRepository;

    @Autowired
    private FamilyRepository familyRepository;

    @Autowired
    private FamilyMembershipRepository membershipRepository;

    @Autowired
    private TestEntityManager entityManager;

    @Test
    void persistsAndLoadsUserAndMembershipControllerAccessWithEntityGraph() {
        Family family = familyRepository.save(new Family("Family A", null));
        AppUser saved = userRepository.save(new AppUser(
                "editor", "$2a$10$hash", "Family Editor", "editor@example.com", false, true));
        membershipRepository.save(new FamilyMembership(
                saved,
                family,
                FamilyRole.USER,
                null,
                Map.of(
                        ControllerModule.PERSON, AccessLevel.READ_WRITE,
                        ControllerModule.TREE, AccessLevel.READ)));

        entityManager.flush();
        entityManager.clear();

        AppUser loaded = userRepository.findByUsernameIgnoreCase("EDITOR").orElseThrow();
        assertThat(loaded.getId()).isEqualTo(saved.getId());
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();

        FamilyMembership membership = membershipRepository
                .findByUserIdAndFamilyId(loaded.getId(), family.getId())
                .orElseThrow();
        assertThat(membership.getControllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ_WRITE)
                .containsEntry(ControllerModule.TREE, AccessLevel.READ);
    }
}
