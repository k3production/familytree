package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.config.LoginProtectionProperties;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class LoginAttemptServiceTest {

    @Mock
    private AppUserRepository userRepository;

    private LoginAttemptService loginAttemptService;

    @BeforeEach
    void setUp() {
        LoginProtectionProperties properties = new LoginProtectionProperties(3);
        loginAttemptService = new LoginAttemptService(userRepository, properties);
    }

    @Test
    void recordFailureIncrementsAttemptsAndPermanentlyLocksAccountAtThreshold() {
        AppUser user = new AppUser("alice", "hash", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "id", 1L);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        loginAttemptService.recordFailure("  Alice ");
        assertThat(user.getFailedLoginAttempts()).isEqualTo(1);
        assertThat(user.isLocked()).isFalse();
        assertThat(user.getLockedAt()).isNull();

        loginAttemptService.recordFailure("alice");
        assertThat(user.getFailedLoginAttempts()).isEqualTo(2);
        assertThat(user.isLocked()).isFalse();
        assertThat(user.getLockedAt()).isNull();

        loginAttemptService.recordFailure("alice");
        assertThat(user.getFailedLoginAttempts()).isEqualTo(3);
        assertThat(user.isLocked()).isTrue();
        assertThat(user.getLockedAt()).isNotNull();
    }

    @Test
    void recordSuccessResetsFailedAttemptsAndSkipsSaveWhenAlreadyClean() {
        AppUser user = new AppUser("alice", "hash", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "failedLoginAttempts", 2);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));

        loginAttemptService.recordSuccess("alice");

        assertThat(user.getFailedLoginAttempts()).isZero();
        assertThat(user.isLocked()).isFalse();
        assertThat(user.getLockedAt()).isNull();
        verify(userRepository).save(user);

        AppUser cleanUser = new AppUser("bob", "hash", "Bob", null, false, true);
        when(userRepository.findByUsernameIgnoreCase("bob")).thenReturn(Optional.of(cleanUser));

        loginAttemptService.recordSuccess("bob");

        verify(userRepository, never()).save(cleanUser);
    }

    @Test
    void recordFailureIgnoresUnknownOrBlankUsername() {
        when(userRepository.findByUsernameIgnoreCase("unknown")).thenReturn(Optional.empty());

        loginAttemptService.recordFailure("unknown");
        loginAttemptService.recordFailure("   ");

        verify(userRepository, never()).save(any());
    }
}
