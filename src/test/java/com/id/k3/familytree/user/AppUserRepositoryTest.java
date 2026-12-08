package com.id.k3.familytree.user;

import static org.assertj.core.api.Assertions.assertThat;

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
    private TestEntityManager entityManager;

    @Test
    void persistsAndLoadsControllerAccessWithEntityGraph() {
        AppUser saved = userRepository.save(new AppUser(
                "editor",
                "$2a$10$hash",
                "Family Editor",
                "editor@example.com",
                UserRole.USER,
                true,
                Map.of(
                        ControllerModule.PERSON, AccessLevel.READ_WRITE,
                        ControllerModule.TREE, AccessLevel.READ)));

        entityManager.flush();
        entityManager.clear();

        AppUser loaded = userRepository.findByUsernameIgnoreCase("EDITOR").orElseThrow();
        assertThat(loaded.getId()).isEqualTo(saved.getId());
        assertThat(loaded.getCreatedAt()).isNotNull();
        assertThat(loaded.getUpdatedAt()).isNotNull();
        assertThat(loaded.getControllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ_WRITE)
                .containsEntry(ControllerModule.TREE, AccessLevel.READ);
    }
}
