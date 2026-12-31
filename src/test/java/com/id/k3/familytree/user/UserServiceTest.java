package com.id.k3.familytree.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.dto.ChangePasswordRequest;
import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdatePasswordRequest;
import com.id.k3.familytree.user.dto.UpdateUserRequest;
import com.id.k3.familytree.user.dto.UserResponse;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private FamilyMembershipRepository membershipRepository;

    @Mock
    private PersonRepository personRepository;

    @Mock
    private FamilyRepository familyRepository;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;
    private Family family1;

    @BeforeEach
    void setUp() {
        family1 = new Family("Family 1", null);
        ReflectionTestUtils.setField(family1, "id", 1L);

        lenient().when(familyContextService.isGlobalAdmin()).thenReturn(true);
        lenient().when(familyContextService.getCurrentFamilyId()).thenReturn(Optional.empty());
        lenient().when(familyRepository.findById(1L)).thenReturn(Optional.of(family1));
        userService = new UserService(
                userRepository,
                membershipRepository,
                personRepository,
                familyRepository,
                familyContextService,
                new AppUserMapper(),
                passwordEncoder);
    }

    @Test
    void createEncodesPasswordNormalizesFieldsAndCreatesInitialMembership() {
        when(userRepository.existsByUsernameIgnoreCase("jdoe")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("jdoe@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 10L);
            return u;
        });
        when(membershipRepository.save(any(FamilyMembership.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateUserRequest request = new CreateUserRequest(
                "  JDoe ",
                "secret123",
                "  Jane Doe ",
                " JDoe@Example.com ",
                UserRole.USER,
                null,
                1L,
                null,
                Map.of(ControllerModule.PERSON, AccessLevel.READ, ControllerModule.TREE, AccessLevel.READ));

        UserResponse response = userService.create(request);

        assertThat(response.username()).isEqualTo("jdoe");
        assertThat(response.fullName()).isEqualTo("Jane Doe");
        assertThat(response.email()).isEqualTo("jdoe@example.com");
        assertThat(response.globalAdmin()).isFalse();
        assertThat(response.role()).isEqualTo(UserRole.USER);
        assertThat(response.familyId()).isEqualTo(1L);
        assertThat(response.enabled()).isTrue();
        assertThat(response.controllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ)
                .containsEntry(ControllerModule.TREE, AccessLevel.READ);
        assertThat(response.memberships()).hasSize(1);

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$encoded");
    }

    @Test
    void createHandlesGlobalAdminAndFamilyAdminRoles() {
        when(userRepository.existsByUsernameIgnoreCase("boss")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse adminResponse = userService.create(new CreateUserRequest(
                "boss",
                "secret123",
                "Boss Admin",
                null,
                UserRole.ADMIN,
                true,
                null,
                null,
                Map.of(ControllerModule.PERSON, AccessLevel.READ)));
        assertThat(adminResponse.globalAdmin()).isTrue();
        assertThat(adminResponse.role()).isEqualTo(UserRole.ADMIN);
        assertThat(adminResponse.familyId()).isNull();
        assertThat(adminResponse.controllerAccess()).isEmpty();

        when(userRepository.existsByUsernameIgnoreCase("fadmin")).thenReturn(false);
        when(membershipRepository.save(any(FamilyMembership.class))).thenAnswer(inv -> inv.getArgument(0));
        UserResponse familyAdminResponse = userService.create(new CreateUserRequest(
                "fadmin",
                "secret123",
                "Family Admin",
                null,
                UserRole.FAMILY_ADMIN,
                true,
                1L,
                null,
                Map.of(ControllerModule.PERSON, AccessLevel.READ)));
        assertThat(familyAdminResponse.globalAdmin()).isFalse();
        assertThat(familyAdminResponse.role()).isEqualTo(UserRole.FAMILY_ADMIN);
        assertThat(familyAdminResponse.familyId()).isEqualTo(1L);
        assertThat(familyAdminResponse.controllerAccess()).isEmpty();
    }

    @Test
    void familyAdminCannotCreateGlobalAdminOrModifyMultiFamilyAccount() {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        when(userRepository.existsByUsernameIgnoreCase("bad")).thenReturn(false);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "bad", "secret123", "Bad", null, UserRole.ADMIN, true, null, null, Map.of())))
                .isInstanceOf(AccessDeniedException.class);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "bad", "secret123", "Bad", null, UserRole.USER, true, 2L, null, Map.of())))
                .isInstanceOf(AccessDeniedException.class);

        AppUser sharedUser = new AppUser("shared", "hash", "Shared", null, false, true);
        ReflectionTestUtils.setField(sharedUser, "id", 50L);
        FamilyMembership m1 = new FamilyMembership(sharedUser, family1, FamilyRole.USER, null, Map.of());
        when(membershipRepository.findByUserIdAndFamilyId(50L, 1L)).thenReturn(Optional.of(m1));
        when(membershipRepository.countByUserId(50L)).thenReturn(2L);

        assertThatThrownBy(() -> userService.delete(50L)).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> userService.updatePassword(50L, new UpdatePasswordRequest("newSecret123")))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void createThrowsConflictOnDuplicateUsernameOrEmail() {
        when(userRepository.existsByUsernameIgnoreCase("existing")).thenReturn(true);
        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "existing", "secret123", "Existing", null, UserRole.USER, true, 1L, null, Map.of())))
                .isInstanceOf(ResourceConflictException.class);

        when(userRepository.existsByUsernameIgnoreCase("fresh")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);
        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "fresh", "secret123", "Fresh", "taken@example.com", UserRole.USER, true, 1L, null, Map.of())))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void updateControllerAccessUpdatesMembershipAndRejectsAdminAndFamilyAdmin() {
        AppUser regularUser = new AppUser("reader", "hash", "Reader", null, false, true);
        ReflectionTestUtils.setField(regularUser, "id", 2L);
        FamilyMembership m = new FamilyMembership(
                regularUser, family1, FamilyRole.USER, null, Map.of(ControllerModule.PERSON, AccessLevel.READ));

        when(userRepository.findById(2L)).thenReturn(Optional.of(regularUser));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(2L)).thenReturn(List.of(m));
        when(membershipRepository.save(any(FamilyMembership.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse updated = userService.updateControllerAccess(
                2L,
                new UpdateControllerAccessRequest(
                        Map.of(ControllerModule.PERSON, AccessLevel.READ_WRITE, ControllerModule.PHOTO, AccessLevel.READ)));

        assertThat(updated.controllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ_WRITE)
                .containsEntry(ControllerModule.PHOTO, AccessLevel.READ);

        AppUser admin = new AppUser("admin", "hash", "Admin", null, true, true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> userService.updateControllerAccess(
                        1L, new UpdateControllerAccessRequest(Map.of(ControllerModule.PERSON, AccessLevel.READ))))
                .isInstanceOf(DomainValidationException.class);

        AppUser familyAdmin = new AppUser("fadmin", "hash", "Family Admin", null, false, true);
        FamilyMembership famAdminM = new FamilyMembership(familyAdmin, family1, FamilyRole.FAMILY_ADMIN, null, Map.of());
        when(userRepository.findById(3L)).thenReturn(Optional.of(familyAdmin));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(3L)).thenReturn(List.of(famAdminM));
        assertThatThrownBy(() -> userService.updateControllerAccess(
                        3L, new UpdateControllerAccessRequest(Map.of(ControllerModule.PERSON, AccessLevel.READ))))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void updateAndDeletePreventRemovingLastActiveAdmin() {
        AppUser lastAdmin = new AppUser("admin", "hash", "Admin", null, true, true);
        when(userRepository.findById(1L)).thenReturn(Optional.of(lastAdmin));
        when(userRepository.countByGlobalAdminTrueAndEnabledTrue()).thenReturn(1L);

        assertThatThrownBy(() -> userService.update(
                        1L, new UpdateUserRequest("Admin", null, UserRole.USER, true, 1L, null, Map.of())))
                .isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> userService.update(
                        1L, new UpdateUserRequest("Admin", null, UserRole.ADMIN, false, null, null, Map.of())))
                .isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> userService.delete(1L))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void updatePasswordEncodesNewPasswordAndMissingUserThrows404() {
        AppUser user = new AppUser("reader", "oldHash", "Reader", null, false, true);
        when(userRepository.findById(5L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newSecret123")).thenReturn("$2a$new");

        userService.updatePassword(5L, new UpdatePasswordRequest("newSecret123"));

        assertThat(user.getPasswordHash()).isEqualTo("$2a$new");
        verify(userRepository).save(user);

        when(userRepository.findById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.getById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void unlockAndPasswordResetClearLoginLockoutAndRespectFamilyAdminBoundaries() {
        AppUser lockedUser = new AppUser("locked", "hash", "Locked User", null, false, true);
        ReflectionTestUtils.setField(lockedUser, "id", 5L);
        lockedUser.recordFailedLogin(1, Instant.now());
        FamilyMembership membership = new FamilyMembership(lockedUser, family1, FamilyRole.USER, null, Map.of());

        when(userRepository.findById(5L)).thenReturn(Optional.of(lockedUser));
        when(userRepository.save(lockedUser)).thenReturn(lockedUser);
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(5L)).thenReturn(List.of(membership));

        UserResponse unlocked = userService.unlock(5L);

        assertThat(unlocked.failedLoginAttempts()).isZero();
        assertThat(unlocked.locked()).isFalse();
        assertThat(unlocked.lockedAt()).isNull();

        lockedUser.recordFailedLogin(1, Instant.now());
        when(passwordEncoder.encode("newSecret123")).thenReturn("$2a$new");
        userService.updatePassword(5L, new UpdatePasswordRequest("newSecret123"));
        assertThat(lockedUser.getFailedLoginAttempts()).isZero();
        assertThat(lockedUser.isLocked()).isFalse();
        assertThat(lockedUser.getLockedAt()).isNull();
        assertThat(lockedUser.isMustChangePassword()).isTrue();

        // FAMILY_ADMIN cannot unlock a user shared across multiple families
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        when(membershipRepository.findByUserIdAndFamilyId(5L, 1L)).thenReturn(Optional.of(membership));
        when(membershipRepository.countByUserId(5L)).thenReturn(2L);

        assertThatThrownBy(() -> userService.unlock(5L)).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void changeOwnPasswordValidatesCurrentPasswordAndClearsMustChangeFlag() {
        AppUser user = new AppUser("alice", "$2a$old", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "id", 8L);
        user.setMustChangePassword(true);
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrongPass", "$2a$old")).thenReturn(false);

        assertThatThrownBy(() -> userService.changeOwnPassword(
                        "alice", new ChangePasswordRequest("wrongPass", "newPassword123")))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("Current password is incorrect");

        when(passwordEncoder.matches("oldPass123", "$2a$old")).thenReturn(true);
        assertThatThrownBy(() -> userService.changeOwnPassword(
                        "alice", new ChangePasswordRequest("oldPass123", "oldPass123")))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("different");

        when(passwordEncoder.matches("newPassword123", "$2a$old")).thenReturn(false);
        when(passwordEncoder.encode("newPassword123")).thenReturn("$2a$new");

        userService.changeOwnPassword("alice", new ChangePasswordRequest("oldPass123", "newPassword123"));

        assertThat(user.getPasswordHash()).isEqualTo("$2a$new");
        assertThat(user.isMustChangePassword()).isFalse();
        verify(userRepository).save(user);
    }

    @Test
    void createAndUpdateValidatePersonLinkUniquenessAndExistenceWithinFamily() {
        when(userRepository.existsByUsernameIgnoreCase("linked")).thenReturn(false);
        when(personRepository.existsByIdAndFamilyId(999L, 1L)).thenReturn(false);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "linked", "secret123", "Linked", null, UserRole.USER, true, 1L, 999L, Map.of())))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessageContaining("999");

        when(personRepository.existsByIdAndFamilyId(10L, 1L)).thenReturn(true);
        when(membershipRepository.existsByPersonId(10L)).thenReturn(true);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "linked", "secret123", "Linked", null, UserRole.USER, true, 1L, 10L, Map.of())))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("10");

        when(membershipRepository.existsByPersonId(10L)).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> {
            AppUser u = inv.getArgument(0);
            ReflectionTestUtils.setField(u, "id", 2L);
            return u;
        });
        when(membershipRepository.save(any(FamilyMembership.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse created = userService.create(new CreateUserRequest(
                "linked", "secret123", "Linked", null, UserRole.USER, true, 1L, 10L, Map.of()));
        assertThat(created.personId()).isEqualTo(10L);

        AppUser existing = new AppUser("linked", "hash", "Linked", null, false, true);
        ReflectionTestUtils.setField(existing, "id", 2L);
        FamilyMembership existingMembership =
                new FamilyMembership(existing, family1, FamilyRole.USER, 10L, Map.of());
        ReflectionTestUtils.setField(existingMembership, "id", 7L);

        when(userRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(membershipRepository.findByUserIdOrderByFamilyIdAsc(2L)).thenReturn(List.of(existingMembership));
        when(personRepository.existsByIdAndFamilyId(20L, 1L)).thenReturn(true);
        when(membershipRepository.existsByPersonIdAndIdNot(20L, 7L)).thenReturn(true);

        assertThatThrownBy(() -> userService.update(
                        2L, new UpdateUserRequest("Linked", null, UserRole.USER, true, 1L, 20L, Map.of())))
                .isInstanceOf(ResourceConflictException.class)
                .hasMessageContaining("20");

        UserResponse unlinked = userService.update(
                2L, new UpdateUserRequest("Linked", null, UserRole.USER, true, 1L, null, Map.of()));
        assertThat(unlinked.personId()).isNull();
    }
}
