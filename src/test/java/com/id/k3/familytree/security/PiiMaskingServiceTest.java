package com.id.k3.familytree.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.AdditionalFieldType;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.PiiVisibility;
import com.id.k3.familytree.person.dto.PersonAdditionalFieldDto;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository.SpouseVisibilityProjection;
import com.id.k3.familytree.relationship.PartnershipStatus;
import com.id.k3.familytree.relationship.dto.PersonTreeNodeDto;
import com.id.k3.familytree.user.AccessLevel;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.ControllerModule;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class PiiMaskingServiceTest {

    @Mock
    private ParentChildRelationshipRepository parentChildRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRepository;

    private PiiMaskingService maskingService;

    private final PersonResponse livingPerson = personResponse(1L, "Ketut Surata", "1944-01-16", null, "Jl. Merdeka 10", PiiVisibility.MASKED);

    private final PersonResponse deceasedPerson = personResponse(3L, "I Made Ancestor", "1910-03-15", "1995-07-20", "Jl. Veteran 5", PiiVisibility.MASKED);

    private final PersonTreeNodeDto livingNode =
            new PersonTreeNodeDto(1L, "Ketut Surata", "1944-01-16", null, "Denpasar", PersonSex.M, "Surata", 0);

    private final PersonTreeNodeDto deceasedNode = new PersonTreeNodeDto(
            3L, "I Made Ancestor", "1910-03-15", "1995-07-20", "Denpasar", PersonSex.M, null, -2);

    @BeforeEach
    void setUp() {
        maskingService = new PiiMaskingService(parentChildRepository, partnershipRepository);
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void returnsUnmaskedPiiForAdminWithoutQueryingLineage() {
        authenticate("ROLE_ADMIN");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);
        PersonTreeNodeDto maskedNode = maskingService.mask(livingNode);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskedPerson.address()).isEqualTo("Jl. Merdeka 10");
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskingService.canWriteFullPii()).isTrue();
        assertThat(maskingService.canReadPhotos()).isTrue();
        verifyNoInteractions(parentChildRepository, partnershipRepository);
    }

    @Test
    void returnsUnmaskedPiiForUserWithPersonPiiReadAuthority() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ", "ACCESS_PERSON_PII_READ");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944-01-16");
        assertThat(maskedPerson.address()).isEqualTo("Jl. Merdeka 10");
        assertThat(maskingService.canWriteFullPii()).isFalse();
        assertThat(maskingService.canReadPhotos()).isFalse();
        verifyNoInteractions(parentChildRepository, partnershipRepository);
    }

    @Test
    void masksAddressAndDateOfBirthToYearOnlyForLivingPersonWhenUserIsUnlinked() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");

        PersonResponse maskedPerson = maskingService.mask(livingPerson);
        PersonTreeNodeDto maskedNode = maskingService.mask(livingNode);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944");
        assertThat(maskedPerson.dateOfDeath()).isNull();
        assertThat(maskedPerson.address()).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1944");
    }

    @Test
    void preservesApproximateYearWhenMaskingLivingPersonDateOfBirth() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");
        PersonResponse approxLiving =
                personResponse(4L, "Approx Living", "1944~", null, "Jl. Merdeka 10", PiiVisibility.MASKED);
        PersonTreeNodeDto approxNode =
                new PersonTreeNodeDto(4L, "Approx Living", "1944~", null, "Denpasar", PersonSex.M, null, 0);

        PersonResponse maskedPerson = maskingService.mask(approxLiving);
        PersonTreeNodeDto maskedNode = maskingService.mask(approxNode);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1944~");
        assertThat(maskedPerson.address()).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1944~");
    }

    @Test
    void doesNotMaskDeceasedRelativesForStandardUser() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");

        PersonResponse unmaskedPerson = maskingService.mask(deceasedPerson);
        PersonTreeNodeDto unmaskedNode = maskingService.mask(deceasedNode);

        assertThat(unmaskedPerson.dateOfBirth()).isEqualTo("1910-03-15");
        assertThat(unmaskedPerson.dateOfDeath()).isEqualTo("1995-07-20");
        assertThat(unmaskedPerson.address()).isEqualTo("Jl. Veteran 5");
        assertThat(unmaskedNode.dateOfBirth()).isEqualTo("1910-03-15");
        assertThat(unmaskedNode.dateOfDeath()).isEqualTo("1995-07-20");
    }

    @Test
    void doesNotMaskPersonWithUnmaskedToAllVisibility() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");
        PersonResponse publicPerson =
                personResponse(99L, "Public Relative", "1985-06-20", null, "Jl. Public 1", PiiVisibility.UNMASKED_TO_ALL);
        PersonTreeNodeDto publicNode =
                new PersonTreeNodeDto(99L, "Public Relative", "1985-06-20", null, "Denpasar", PersonSex.F, null, 0);

        PersonResponse maskedPerson = maskingService.mask(publicPerson);
        PersonTreeNodeDto maskedNode = maskingService.mask(publicNode, PiiVisibility.UNMASKED_TO_ALL);

        assertThat(maskedPerson.dateOfBirth()).isEqualTo("1985-06-20");
        assertThat(maskedPerson.address()).isEqualTo("Jl. Public 1");
        assertThat(maskedNode.dateOfBirth()).isEqualTo("1985-06-20");
        verifyNoInteractions(parentChildRepository, partnershipRepository);
    }

    @Test
    void linkedUserSeesSelfAllAncestorsAllDescendantsOwnSpouseAndOptedInDescendantSpouseUnmasked() {
        // Lineage: grandparent(1) -> parent(2) -> self(3) -> child(4) -> grandchild(5)
        // Own spouse: spouse(6) [SPOUSE], exSpouse(7) [EX_SPOUSE - excluded from active query]
        // Child's spouse (default MASKED): childSpouseMasked(8)
        // Grandchild's spouse (UNMASKED_TO_PARENTS): grandchildSpouseOptIn(9)
        // Sibling: sibling(10)
        authenticateLinkedUser(3L);

        when(parentChildRepository.findParentIdsByChildIdIn(Set.of(3L))).thenReturn(List.of(2L));
        when(parentChildRepository.findParentIdsByChildIdIn(Set.of(2L))).thenReturn(List.of(1L));
        when(parentChildRepository.findParentIdsByChildIdIn(Set.of(1L))).thenReturn(List.of());

        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(3L))).thenReturn(List.of(4L));
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(4L))).thenReturn(List.of(5L));
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(5L))).thenReturn(List.of());

        when(partnershipRepository.findSpouseVisibilityByPersonIdsAndStatus(
                        Set.of(3L, 4L, 5L), PartnershipStatus.SPOUSE))
                .thenReturn(List.of(
                        new SpouseVisibilityProjection(3L, PiiVisibility.MASKED, 6L, PiiVisibility.MASKED),
                        new SpouseVisibilityProjection(4L, PiiVisibility.MASKED, 8L, PiiVisibility.MASKED),
                        new SpouseVisibilityProjection(5L, PiiVisibility.MASKED, 9L, PiiVisibility.UNMASKED_TO_PARENTS)));

        Set<Long> unmaskedIds = maskingService.resolveUnmaskedPersonIdsForCurrentUser();

        assertThat(unmaskedIds).containsExactlyInAnyOrder(1L, 2L, 3L, 4L, 5L, 6L, 9L);

        // Unmasked: self, grandparent, parent, child, grandchild, own spouse, opted-in descendant spouse
        for (Long id : List.of(1L, 2L, 3L, 4L, 5L, 6L, 9L)) {
            PersonResponse response = personResponse(id, "Person " + id, "1980-04-15", null, "Jl. Test " + id, PiiVisibility.MASKED);
            PersonResponse result = maskingService.mask(response, unmaskedIds);
            assertThat(result.dateOfBirth()).as("DOB for person %d", id).isEqualTo("1980-04-15");
            assertThat(result.address()).as("Address for person %d", id).isEqualTo("Jl. Test " + id);
        }

        // Masked: ex-spouse(7), default-masked descendant spouse(8), sibling(10)
        for (Long id : List.of(7L, 8L, 10L)) {
            PersonResponse response = personResponse(id, "Person " + id, "1980-04-15", null, "Jl. Test " + id, PiiVisibility.MASKED);
            PersonResponse result = maskingService.mask(response, unmaskedIds);
            assertThat(result.dateOfBirth()).as("DOB for person %d", id).isEqualTo("1980");
            assertThat(result.address()).as("Address for person %d", id).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        }
    }

    @Test
    void masksPiiWhenUnauthenticatedAndPreservesNullAddress() {
        PersonResponse withoutAddress =
                personResponse(2L, "Etty", "1949-01-31", null, null, PiiVisibility.MASKED);

        PersonResponse masked = maskingService.mask(withoutAddress);

        assertThat(masked.dateOfBirth()).isEqualTo("1949");
        assertThat(masked.dateOfDeath()).isNull();
        assertThat(masked.address()).isNull();
    }

    @Test
    void omitsSensitiveAdditionalFieldsForMaskedLivingPersonAndKeepsNonSensitive() {
        authenticate("ROLE_USER", "ACCESS_PERSON_READ");
        PersonAdditionalFieldDto sensitivePhone = new PersonAdditionalFieldDto(
                "phone", "Phone", AdditionalFieldType.STRING, "555-0199", true);
        PersonAdditionalFieldDto publicOccupation = new PersonAdditionalFieldDto(
                "occupation", "Occupation", AdditionalFieldType.STRING, "Teacher", false);
        PersonResponse withFields = new PersonResponse(
                10L,
                "Living Member",
                "1990-05-10",
                null,
                "Denpasar",
                PersonSex.F,
                null,
                "Jl. Mawar 1",
                PiiVisibility.MASKED,
                List.of(sensitivePhone, publicOccupation),
                List.of());

        PersonResponse masked = maskingService.mask(withFields);

        assertThat(masked.dateOfBirth()).isEqualTo("1990");
        assertThat(masked.address()).isEqualTo(PiiMaskingService.MASKED_ADDRESS);
        assertThat(masked.additionalFields()).containsExactly(publicOccupation);
    }

    @Test
    void recognizesPiiWriteAndPhotoReadAuthorities() {
        authenticate("ROLE_USER", "ACCESS_PERSON_PII_WRITE", "ACCESS_PHOTO_READ");

        assertThat(maskingService.canWriteFullPii()).isTrue();
        assertThat(maskingService.canReadPhotos()).isTrue();
        assertThat(maskingService.canReadFullPii()).isFalse();
    }

    private PersonResponse personResponse(
            Long id, String name, String dob, String dod, String address, PiiVisibility visibility) {
        return new PersonResponse(
                id, name, dob, dod, "Denpasar", PersonSex.M, null, address, visibility, List.of(), List.of());
    }

    private void authenticate(String... authorities) {
        List<SimpleGrantedAuthority> granted =
                List.of(authorities).stream().map(SimpleGrantedAuthority::new).toList();
        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("tester", "n/a", granted));
    }

    private void authenticateLinkedUser(Long personId) {
        Family family = new Family("Family A", null);
        ReflectionTestUtils.setField(family, "id", 1L);
        AppUser user = new AppUser("member", "hash", "Family Member", null, false, true);
        ReflectionTestUtils.setField(user, "id", 50L);
        FamilyMembership membership = new FamilyMembership(
                user,
                family,
                FamilyRole.USER,
                personId,
                Map.of(ControllerModule.PERSON, AccessLevel.READ, ControllerModule.TREE, AccessLevel.READ));
        AppUserDetails details = AppUserDetails.forMembership(user, membership);
        SecurityContextHolder.getContext()
                .setAuthentication(
                        UsernamePasswordAuthenticationToken.authenticated(details, "n/a", details.getAuthorities()));
    }
}
