package com.id.k3.familytree.user;

import com.id.k3.familytree.config.BootstrapAdminProperties;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Seeds an initial ADMIN account on startup when enabled and no ADMIN exists in the database.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final BootstrapAdminProperties properties;
    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (!properties.enabled()) {
            return;
        }
        if (userRepository.existsByRole(UserRole.ADMIN)) {
            return;
        }
        if (isBlank(properties.username()) || isBlank(properties.password())) {
            log.warn("Bootstrap admin enabled but username or password is blank; skipping admin seeding");
            return;
        }

        String normalizedUsername = properties.username().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByUsernameIgnoreCase(normalizedUsername)) {
            log.warn("Bootstrap admin username={} already exists; skipping admin seeding", normalizedUsername);
            return;
        }

        String fullName = isBlank(properties.fullName()) ? "System Administrator" : properties.fullName().trim();
        String normalizedEmail = isBlank(properties.email()) ? null : properties.email().trim().toLowerCase(Locale.ROOT);

        AppUser admin = new AppUser(
                normalizedUsername,
                passwordEncoder.encode(properties.password()),
                fullName,
                normalizedEmail,
                UserRole.ADMIN,
                true,
                Map.of());

        userRepository.save(admin);
        log.info("Seeded initial bootstrap ADMIN user username={}", normalizedUsername);
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
