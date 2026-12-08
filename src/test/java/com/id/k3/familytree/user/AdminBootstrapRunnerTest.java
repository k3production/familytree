package com.id.k3.familytree.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.config.BootstrapAdminProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapRunnerTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void seedsAdminWhenEnabledAndNoAdminExists() {
        BootstrapAdminProperties props =
                new BootstrapAdminProperties(true, "Admin", "secret123", "System Admin", "Admin@Local.test");
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(false);
        when(userRepository.existsByUsernameIgnoreCase("admin")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$hashed");

        AdminBootstrapRunner runner = new AdminBootstrapRunner(props, userRepository, passwordEncoder);
        runner.run(new DefaultApplicationArguments());

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        AppUser saved = captor.getValue();
        assertThat(saved.getUsername()).isEqualTo("admin");
        assertThat(saved.getEmail()).isEqualTo("admin@local.test");
        assertThat(saved.getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(saved.isEnabled()).isTrue();
        assertThat(saved.getPasswordHash()).isEqualTo("$2a$hashed");
    }

    @Test
    void skipsWhenDisabledOrAdminAlreadyExists() {
        BootstrapAdminProperties disabled =
                new BootstrapAdminProperties(false, "admin", "secret123", "Admin", null);
        new AdminBootstrapRunner(disabled, userRepository, passwordEncoder)
                .run(new DefaultApplicationArguments());
        verify(userRepository, never()).save(any());

        BootstrapAdminProperties enabled =
                new BootstrapAdminProperties(true, "admin", "secret123", "Admin", null);
        when(userRepository.existsByRole(UserRole.ADMIN)).thenReturn(true);
        new AdminBootstrapRunner(enabled, userRepository, passwordEncoder)
                .run(new DefaultApplicationArguments());
        verify(userRepository, never()).save(any());
    }
}
