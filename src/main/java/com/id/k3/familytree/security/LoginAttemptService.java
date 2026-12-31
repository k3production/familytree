package com.id.k3.familytree.security;

import com.id.k3.familytree.config.LoginProtectionProperties;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import java.time.Instant;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Tracks failed login attempts and manages temporary account lockout state on {@link AppUser}.
 */
@Slf4j
@RequiredArgsConstructor
@Service
public class LoginAttemptService {

    private final AppUserRepository userRepository;
    private final LoginProtectionProperties properties;

    @Transactional
    public void recordFailure(String username) {
        String normalized = normalizeUsername(username);
        if (normalized == null) {
            return;
        }
        userRepository.findByUsernameIgnoreCase(normalized).ifPresent(user -> {
            Instant now = Instant.now();
            boolean lockedNow = user.recordFailedLogin(properties.maxFailedAttempts(), now);
            userRepository.save(user);
            if (lockedNow) {
                log.warn(
                        "Locked account after failed logins userId={} username={} attempts={} lockedAt={}",
                        user.getId(),
                        user.getUsername(),
                        user.getFailedLoginAttempts(),
                        user.getLockedAt());
            } else {
                log.info(
                        "Recorded failed login userId={} username={} attempts={}",
                        user.getId(),
                        user.getUsername(),
                        user.getFailedLoginAttempts());
            }
        });
    }

    @Transactional
    public void recordSuccess(String username) {
        String normalized = normalizeUsername(username);
        if (normalized == null) {
            return;
        }
        userRepository.findByUsernameIgnoreCase(normalized).ifPresent(user -> {
            if (user.resetLoginLockout()) {
                userRepository.save(user);
            }
        });
    }

    private String normalizeUsername(String username) {
        if (username == null || username.isBlank()) {
            return null;
        }
        return username.trim().toLowerCase(Locale.ROOT);
    }
}
