package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.AppUserRepository;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import com.id.k3.familytree.user.FamilyRole;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class AppUserDetailsServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private FamilyMembershipRepository membershipRepository;

    private AppUserDetailsService userDetailsService;

    @BeforeEach
    void setUp() {
        userDetailsService = new AppUserDetailsService(userRepository, membershipRepository);
    }

    @Test
    void adminGetsRoleAdminAndAllReadWriteAuthorities() {
        AppUser admin = new AppUser("admin", "hash", "Admin", null, true, true);
        ReflectionTestUtils.setField(admin, "id", 1L);
        when(userRepository.findByUsernameIgnoreCase("admin")).thenReturn(Optional.of(admin));

        AppUserDetails details = userDetailsService.loadUserByUsername("  ADMIN ");

        assertThat(details.isEnabled()).isTrue();
        assertThat(details.isGlobalAdmin()).isTrue();
        assertThat(details.getActiveFamilyId()).isNull();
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
    void singleFamilyUserAutoSelectsFamilyAndGetsConfiguredAuthorities() {
        Family family = new Family("Family A", null);
        ReflectionTestUtils.setField(family, "id", 10L);
        AppUser user = new AppUser("viewer", "hash", "Viewer", null, false, false);
        ReflectionTestUtils.setField(user, "id", 2L);
        FamilyMembership membership = new FamilyMembership(
                user,
                family,
                FamilyRole.USER,
                5L,
                Map.of(
                        ControllerModule.PERSON, AccessLevel.READ,
                        ControllerModule.PHOTO, AccessLevel.READ_WRITE));

        when(userRepository.findByUsernameIgnoreCase("viewer")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(2L)).thenReturn(List.of(membership));

        AppUserDetails details = userDetailsService.loadUserByUsername("viewer");

        assertThat(details.isEnabled()).isFalse();
        assertThat(details.getActiveFamilyId()).isEqualTo(10L);
        assertThat(details.getPersonId()).isEqualTo(5L);
        assertThat(details.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder(
                        "ROLE_USER", "ACCESS_PERSON_READ", "ACCESS_PHOTO_READ", "ACCESS_PHOTO_WRITE");
    }

    @Test
    void multiFamilyUserStartsWithoutActiveFamilyAndLoadsMembershipForJwt() {
        Family famA = new Family("Family A", null);
        ReflectionTestUtils.setField(famA, "id", 10L);
        Family famB = new Family("Family B", null);
        ReflectionTestUtils.setField(famB, "id", 20L);
        AppUser user = new AppUser("multi", "hash", "Multi User", null, false, true);
        ReflectionTestUtils.setField(user, "id", 3L);

        FamilyMembership mA = new FamilyMembership(user, famA, FamilyRole.FAMILY_ADMIN, 100L, Map.of());
        FamilyMembership mB = new FamilyMembership(
                user, famB, FamilyRole.USER, 200L, Map.of(ControllerModule.PERSON, AccessLevel.READ));

        when(userRepository.findByUsernameIgnoreCase("multi")).thenReturn(Optional.of(user));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(3L)).thenReturn(List.of(mA, mB));

        AppUserDetails onLogin = userDetailsService.loadUserByUsername("multi");
        assertThat(onLogin.getActiveFamilyId()).isNull();

        when(membershipRepository.findByUserIdAndFamilyId(3L, 10L)).thenReturn(Optional.of(mA));
        AppUserDetails inFamA = userDetailsService.loadForJwt("multi", 10L);
        assertThat(inFamA.getActiveFamilyId()).isEqualTo(10L);
        assertThat(inFamA.getPersonId()).isEqualTo(100L);
        assertThat(inFamA.getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_FAMILY_ADMIN", "ACCESS_PERSON_WRITE");

        when(membershipRepository.findByUserIdAndFamilyId(3L, 99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userDetailsService.loadForJwt("multi", 99L))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void unknownUsernameThrowsUsernameNotFoundException() {
        when(userRepository.findByUsernameIgnoreCase("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userDetailsService.loadUserByUsername("missing"))
                .isInstanceOf(UsernameNotFoundException.class);
    }

    @Test
    void lockedUserStaysLockedUntilReset() {
        AppUser lockedUser = new AppUser("locked", "hash", "Locked", null, false, true);
        ReflectionTestUtils.setField(lockedUser, "id", 4L);
        lockedUser.recordFailedLogin(1, Instant.now());

        when(userRepository.findByUsernameIgnoreCase("locked")).thenReturn(Optional.of(lockedUser));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(4L)).thenReturn(List.of());

        AppUserDetails lockedDetails = userDetailsService.loadUserByUsername("locked");
        assertThat(lockedDetails.isAccountNonLocked()).isFalse();

        lockedUser.resetLoginLockout();
        AppUserDetails unlockedDetails = userDetailsService.loadUserByUsername("locked");
        assertThat(unlockedDetails.isAccountNonLocked()).isTrue();
    }
}
