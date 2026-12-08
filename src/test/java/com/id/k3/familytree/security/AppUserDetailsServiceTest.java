package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.UserRole;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

@ExtendWith(MockitoExtension.class)
class AppUserDetailsServiceTest {

    @Mock
    private AppUserRepository userRepository;

    private AppUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        userDetailsService = new AppUserDetailsService(userRepository);
    }

    @Test
    void adminGetsRoleAdminAndAllReadWriteAuthorities() {
        AppUser admin = new AppUser("admin", "hash", "Admin", null, UserRole.ADMIN, true, Map.of());
        when(userRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(admin));

        AppUserDetails details = userDetailsService.loadUserByUsername("  ADMIN ");

        assertThat(details.isEnabled()).isTrue();
        assertThat(details.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains(
                        "ROLE_ADMIN",
                        "ACCESS_PERSON_READ",
                        "ACCESS_PERSON_WRITE",
                        "ACCESS_PHOTO_READ",
                        "ACCESS_PHOTO_WRITE",
                        "ACCESS_RELATIONSHIP_READ",
                        "ACCESS_RELATIONSHIP_WRITE",
                        "ACCESS_TREE_READ",
                        "ACCESS_TREE_WRITE",
                        "ACCESS_ADDITIONAL_FIELD_READ",
                        "ACCESS_ADDITIONAL_FIELD_WRITE");
    }

    @Test
    void userGetsOnlyConfiguredReadAndWriteAuthorities() {
        AppUser user = new AppUser(
                "viewer",
                "hash",
                "Viewer",
                null,
                UserRole.USER,
                false,
                Map.of(
                        ControllerModule.PERSON, AccessLevel.READ,
                        ControllerModule.PHOTO, AccessLevel.READ_WRITE));
        when(userRepository.findByUsernameIgnoreCase("viewer")).thenReturn(Optional.of(user));

        AppUserDetails details = userDetailsService.loadUserByUsername("viewer");

        assertThat(details.isEnabled()).isFalse();
        assertThat(details.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_USER", "ACCESS_PERSON_READ", "ACCESS_PHOTO_READ", "ACCESS_PHOTO_WRITE");
    }

    @Test
    void unknownUsernameThrowsUsernameNotFoundException() {
        when(userRepository.findByUsernameIgnoreCase("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }
}
