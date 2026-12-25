package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.family.FamilyRepository;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FamilyContextServiceTest {

    @Mock
    private FamilyRepository familyRepository;

    private FamilyContextService service;

    @BeforeEach
    void setUp() {
        service = new FamilyContextService(familyRepository);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void requiresAdminToSwitchFamilyBeforeAccessingFamilyScopedData() {
        AppUser admin = new AppUser("admin", "hash", "Admin", null, true, true);
        AppUserDetails details = AppUserDetails.forGlobalAdmin(admin, null);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(details, "jwt", details.getAuthorities()));

        assertThat(service.isGlobalAdmin()).isTrue();
        assertThat(service.getCurrentFamilyId()).isEmpty();
        assertThatThrownBy(() -> service.requireCurrentFamilyId())
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("/auth/switch-family");

        AppUserDetails switched = details.withActiveFamilyId(10L);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(switched, "jwt", switched.getAuthorities()));

        when(familyRepository.existsById(10L)).thenReturn(true);
        assertThat(service.requireCurrentFamilyId()).isEqualTo(10L);

        when(familyRepository.existsById(10L)).thenReturn(false);
        assertThatThrownBy(() -> service.requireCurrentFamilyId())
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void resolvesActiveFamilyForFamilyAdminMembership() {
        Family family = new Family("Family 7", null);
        ReflectionTestUtils.setField(family, "id", 7L);
        AppUser familyAdmin = new AppUser("fadmin", "hash", "Family Admin", null, false, true);
        FamilyMembership membership =
                new FamilyMembership(familyAdmin, family, FamilyRole.FAMILY_ADMIN, null, Map.of());
        AppUserDetails details = AppUserDetails.forMembership(familyAdmin, membership);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(details, "jwt", details.getAuthorities()));

        assertThat(service.isGlobalAdmin()).isFalse();
        assertThat(service.isFamilyAdmin()).isTrue();
        assertThat(service.requireCurrentFamilyId()).isEqualTo(7L);
    }
}
