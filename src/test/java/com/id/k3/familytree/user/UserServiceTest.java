package com.id.k3.familytree.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdatePasswordRequest;
import com.id.k3.familytree.user.dto.UpdateUserRequest;
import com.id.k3.familytree.user.dto.UserResponse;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        AppUserMapper mapper = Mappers.getMapper(AppUserMapper.class);
        userService = new UserService(userRepository, mapper, passwordEncoder);
    }

    @Test
    void createEncodesPasswordNormalizesFieldsAndStoresUserControllerAccess() {
        when(userRepository.existsByUsernameIgnoreCase("jdoe")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("jdoe@example.com")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateUserRequest request = new CreateUserRequest(
                "  JDoe ",
                "secret123",
                "  Jane Doe ",
                " JDoe@Example.com ",
                UserRole.USER,
                null,
                Map.of(ControllerModule.PERSON, AccessLevel.READ, ControllerModule.TREE, AccessLevel.READ));

        UserResponse response = userService.create(request);

        assertThat(response.username()).isEqualTo("jdoe");
        assertThat(response.fullName()).isEqualTo("Jane Doe");
        assertThat(response.email()).isEqualTo("jdoe@example.com");
        assertThat(response.role()).isEqualTo(UserRole.USER);
        assertThat(response.enabled()).isTrue();
        assertThat(response.controllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ)
                .containsEntry(ControllerModule.TREE, AccessLevel.READ);

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertThat(captor.getValue().getPasswordHash()).isEqualTo("$2a$encoded");
    }

    @Test
    void createClearsControllerAccessForAdminRole() {
        when(userRepository.existsByUsernameIgnoreCase("boss")).thenReturn(false);
        when(passwordEncoder.encode("secret123")).thenReturn("$2a$encoded");
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateUserRequest request = new CreateUserRequest(
                "boss",
                "secret123",
                "Boss Admin",
                null,
                UserRole.ADMIN,
                true,
                Map.of(ControllerModule.PERSON, AccessLevel.READ));

        UserResponse response = userService.create(request);

        assertThat(response.role()).isEqualTo(UserRole.ADMIN);
        assertThat(response.controllerAccess()).isEmpty();
    }

    @Test
    void createThrowsConflictOnDuplicateUsernameOrEmail() {
        when(userRepository.existsByUsernameIgnoreCase("existing")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "existing", "secret123", "Existing", null, UserRole.USER, true, Map.of())))
                .isInstanceOf(ResourceConflictException.class);

        when(userRepository.existsByUsernameIgnoreCase("fresh")).thenReturn(false);
        when(userRepository.existsByEmailIgnoreCase("taken@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest(
                        "fresh", "secret123", "Fresh", "taken@example.com", UserRole.USER, true, Map.of())))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void updateControllerAccessUpdatesUserAndRejectsAdmin() {
        AppUser regularUser = new AppUser(
                "reader", "hash", "Reader", null, UserRole.USER, true, Map.of(ControllerModule.PERSON, AccessLevel.READ));
        when(userRepository.findWithAccessById(2L)).thenReturn(Optional.of(regularUser));
        when(userRepository.save(any(AppUser.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse updated = userService.updateControllerAccess(
                2L,
                new UpdateControllerAccessRequest(
                        Map.of(ControllerModule.PERSON, AccessLevel.READ_WRITE, ControllerModule.PHOTO, AccessLevel.READ)));

        assertThat(updated.controllerAccess())
                .containsEntry(ControllerModule.PERSON, AccessLevel.READ_WRITE)
                .containsEntry(ControllerModule.PHOTO, AccessLevel.READ);

        AppUser admin = new AppUser("admin", "hash", "Admin", null, UserRole.ADMIN, true, Map.of());
        when(userRepository.findWithAccessById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userService.updateControllerAccess(
                        1L, new UpdateControllerAccessRequest(Map.of(ControllerModule.PERSON, AccessLevel.READ))))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void updateAndDeletePreventRemovingLastActiveAdmin() {
        AppUser lastAdmin = new AppUser("admin", "hash", "Admin", null, UserRole.ADMIN, true, Map.of());
        when(userRepository.findWithAccessById(1L)).thenReturn(Optional.of(lastAdmin));
        when(userRepository.countByRoleAndEnabledTrue(UserRole.ADMIN)).thenReturn(1L);

        assertThatThrownBy(() -> userService.update(
                        1L, new UpdateUserRequest("Admin", null, UserRole.USER, true, Map.of())))
                .isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> userService.update(
                        1L, new UpdateUserRequest("Admin", null, UserRole.ADMIN, false, Map.of())))
                .isInstanceOf(DomainValidationException.class);

        assertThatThrownBy(() -> userService.delete(1L))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void updatePasswordEncodesNewPasswordAndMissingUserThrows404() {
        AppUser user = new AppUser("reader", "oldHash", "Reader", null, UserRole.USER, true, Map.of());
        when(userRepository.findWithAccessById(5L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("newSecret123")).thenReturn("$2a$new");

        userService.updatePassword(5L, new UpdatePasswordRequest("newSecret123"));

        assertThat(user.getPasswordHash()).isEqualTo("$2a$new");
        verify(userRepository).save(user);

        when(userRepository.findWithAccessById(99L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> userService.getById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
