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
import com.id.k3.familytree.user.dto.CreateFamilyMembershipRequest;
import com.id.k3.familytree.user.dto.FamilyMembershipResponse;
import com.id.k3.familytree.user.dto.UpdateFamilyMembershipRequest;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FamilyMembershipServiceTest {

    @Mock
    private FamilyMembershipRepository membershipRepository;

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private FamilyRepository familyRepository;

    @Mock
    private PersonRepository personRepository;

    @Mock
    private FamilyContextService familyContextService;

    private FamilyMembershipService service;
    private Family family;

    @BeforeEach
    void setUp() {
        family = new Family("Family B", null);
        ReflectionTestUtils.setField(family, "id", 2L);
        lenient().when(familyContextService.isGlobalAdmin()).thenReturn(true);
        service = new FamilyMembershipService(
                membershipRepository, userRepository, familyRepository, personRepository, familyContextService);
    }

    @Test
    void createLinksExistingUserToFamilyAndRejectsGlobalAdminOrDuplicates() {
        AppUser user = new AppUser("alice", "hash", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "id", 10L);
        when(familyRepository.findById(2L)).thenReturn(Optional.of(family));
        when(userRepository.findByUsernameIgnoreCase("alice")).thenReturn(Optional.of(user));
        when(membershipRepository.existsByUserIdAndFamilyId(10L, 2L)).thenReturn(false);
        when(personRepository.existsByIdAndFamilyId(50L, 2L)).thenReturn(true);
        when(membershipRepository.existsByPersonId(50L)).thenReturn(false);
        when(membershipRepository.save(any(FamilyMembership.class))).thenAnswer(inv -> {
            FamilyMembership m = inv.getArgument(0);
            ReflectionTestUtils.setField(m, "id", 99L);
            return m;
        });

        FamilyMembershipResponse created = service.create(
                2L,
                new CreateFamilyMembershipRequest(
                        null, "Alice", FamilyRole.USER, 50L, Map.of(ControllerModule.PERSON, AccessLevel.READ)));

        assertThat(created.id()).isEqualTo(99L);
        assertThat(created.userId()).isEqualTo(10L);
        assertThat(created.familyId()).isEqualTo(2L);
        assertThat(created.personId()).isEqualTo(50L);

        when(membershipRepository.existsByUserIdAndFamilyId(10L, 2L)).thenReturn(true);
        assertThatThrownBy(() -> service.create(
                        2L, new CreateFamilyMembershipRequest(null, "alice", FamilyRole.USER, null, Map.of())))
                .isInstanceOf(ResourceConflictException.class);

        AppUser admin = new AppUser("admin", "hash", "Admin", null, true, true);
        ReflectionTestUtils.setField(admin, "id", 1L);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        assertThatThrownBy(() -> service.create(
                        2L, new CreateFamilyMembershipRequest(1L, null, FamilyRole.FAMILY_ADMIN, null, Map.of())))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void familyAdminCanUpdateAndDeleteOwnFamilyMembershipsButNotOtherFamilies() {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(2L);

        AppUser user = new AppUser("alice", "hash", "Alice", null, false, true);
        ReflectionTestUtils.setField(user, "id", 10L);
        FamilyMembership existing = new FamilyMembership(user, family, FamilyRole.USER, null, Map.of());
        ReflectionTestUtils.setField(existing, "id", 5L);

        when(membershipRepository.findByIdAndFamilyId(5L, 2L)).thenReturn(Optional.of(existing));
        when(membershipRepository.save(existing)).thenReturn(existing);

        FamilyMembershipResponse updated = service.update(
                2L, 5L, new UpdateFamilyMembershipRequest(FamilyRole.FAMILY_ADMIN, null, Map.of()));
        assertThat(updated.role()).isEqualTo(FamilyRole.FAMILY_ADMIN);

        service.delete(2L, 5L);
        verify(membershipRepository).delete(existing);

        assertThatThrownBy(() -> service.getById(99L, 5L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
