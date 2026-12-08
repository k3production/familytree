package com.id.k3.familytree.security;

import com.id.k3.familytree.user.AppUserRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Loads application users and their per-controller authorities for Spring Security.
 */
@RequiredArgsConstructor
@Service
public class AppUserDetailsService implements UserDetailsService {

    private final AppUserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public AppUserDetails loadUserByUsername(String username) {
        if (username == null || username.isBlank()) {
            throw new UsernameNotFoundException("Username must not be blank");
        }
        String normalized = username.trim().toLowerCase(Locale.ROOT);
        return userRepository
                .findByUsernameIgnoreCase(normalized)
                .map(AppUserDetails::from)
                .orElseThrow(() -> new UsernameNotFoundException("User not found: " + normalized));
    }
}
