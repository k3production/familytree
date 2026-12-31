package com.id.k3.familytree.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.person.Person;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ApprovalPolicyServiceTest {

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private ParentChildRelationshipRepository parentChildRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRepository;

    private ApprovalPolicyService policyService;

    @BeforeEach
    void setUp() {
        policyService = new ApprovalPolicyService(
                familyContextService, parentChildRepository, partnershipRepository);
    }

    @Test
    void globalAdminAndFamilyAdminBypassApproval() {
        Person other = person(99L, null);
        when(familyContextService.isGlobalAdmin()).thenReturn(true);

        assertThat(policyService.requiresApprovalForPersonMutation(other)).isFalse();
        assertThat(policyService.requiresApprovalForParentChildCreate(other, person(100L, null))).isFalse();
        assertThat(policyService.requiresApprovalForPartnershipCreate(other, person(100L, null))).isFalse();
        assertThat(policyService.requiresApprovalForRelationshipMutation(99L, 100L)).isFalse();

        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.isFamilyAdmin()).thenReturn(true);

        assertThat(policyService.requiresApprovalForPersonMutation(other)).isFalse();
    }

    @Test
    void regularUserCanMutateSelfDirectDescendantsAndOwnUnlinkedPersonOnly() {
        mockRegularUser(50L, 10L);
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(10L))).thenReturn(List.of(20L));
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(20L))).thenReturn(List.of(30L));
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(30L))).thenReturn(List.of());

        Person self = person(10L, null);
        Person child = person(20L, null);
        Person grandchild = person(30L, null);
        Person parent = person(5L, null);
        Person ownNewUnlinked = person(40L, 50L);
        Person ownAlreadyLinked = person(41L, 50L);

        when(parentChildRepository.existsByParentIdOrChildId(40L, 40L)).thenReturn(false);
        when(partnershipRepository.existsByPersonAIdOrPersonBId(40L, 40L)).thenReturn(false);
        when(parentChildRepository.existsByParentIdOrChildId(41L, 41L)).thenReturn(true);

        assertThat(policyService.requiresApprovalForPersonMutation(self)).isFalse();
        assertThat(policyService.requiresApprovalForPersonMutation(child)).isFalse();
        assertThat(policyService.requiresApprovalForPersonMutation(grandchild)).isFalse();
        assertThat(policyService.requiresApprovalForPersonMutation(ownNewUnlinked)).isFalse();

        assertThat(policyService.requiresApprovalForPersonMutation(parent)).isTrue();
        assertThat(policyService.requiresApprovalForPersonMutation(ownAlreadyLinked)).isTrue();
    }

    @Test
    void parentChildCreateAllowsNewUnlinkedChildUnderSelfOrDescendantAndBlocksExistingOrAncestors() {
        mockRegularUser(50L, 10L);
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(10L))).thenReturn(List.of(20L));
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(20L))).thenReturn(List.of());

        Person self = person(10L, null);
        Person child = person(20L, null);
        Person ancestor = person(5L, null);
        Person existingOther = person(99L, 77L);
        Person newBaby = person(40L, 50L);

        when(parentChildRepository.existsByParentIdOrChildId(40L, 40L)).thenReturn(false);
        when(partnershipRepository.existsByPersonAIdOrPersonBId(40L, 40L)).thenReturn(false);

        // Adding own newly created baby as child of self or descendant -> immediate
        assertThat(policyService.requiresApprovalForParentChildCreate(self, newBaby)).isFalse();
        assertThat(policyService.requiresApprovalForParentChildCreate(child, newBaby)).isFalse();

        // Linking an existing person as child of self -> requires approval
        assertThat(policyService.requiresApprovalForParentChildCreate(self, existingOther)).isTrue();

        // Linking a parent above self -> requires approval
        assertThat(policyService.requiresApprovalForParentChildCreate(ancestor, self)).isTrue();
    }

    @Test
    void partnershipCreateAllowsNewUnlinkedSpouseForSelfOrDescendantAndBlocksExistingPerson() {
        mockRegularUser(50L, 10L);
        when(parentChildRepository.findChildIdsByParentIdIn(Set.of(10L))).thenReturn(List.of());

        Person self = person(10L, null);
        Person newSpouse = person(40L, 50L);
        Person existingOther = person(99L, 77L);

        when(parentChildRepository.existsByParentIdOrChildId(40L, 40L)).thenReturn(false);
        when(partnershipRepository.existsByPersonAIdOrPersonBId(40L, 40L)).thenReturn(false);

        assertThat(policyService.requiresApprovalForPartnershipCreate(self, newSpouse)).isFalse();
        assertThat(policyService.requiresApprovalForPartnershipCreate(self, existingOther)).isTrue();
    }

    @Test
    void unlinkedUserRequiresApprovalForAllExistingPersonsAndRelationships() {
        mockRegularUser(50L, null);
        Person existing = person(10L, 77L);

        assertThat(policyService.requiresApprovalForPersonMutation(existing)).isTrue();
        assertThat(policyService.requiresApprovalForRelationshipMutation(10L, 20L)).isTrue();
    }

    private void mockRegularUser(Long userId, Long linkedPersonId) {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.isFamilyAdmin()).thenReturn(false);
        Family family = new Family("Test", null);
        ReflectionTestUtils.setField(family, "id", 1L);
        AppUser user = new AppUser("regular", "hash", "Regular", null, false, true);
        ReflectionTestUtils.setField(user, "id", userId);
        FamilyMembership membership = new FamilyMembership(user, family, FamilyRole.USER, linkedPersonId, Map.of());
        AppUserDetails details = AppUserDetails.forMembership(user, membership);
        when(familyContextService.getCurrentUserDetails()).thenReturn(Optional.of(details));
    }

    private Person person(Long id, Long createdByUserId) {
        Person p = new Person("Person " + id, "1990-01-01", "Bali", PersonSex.M, null, null);
        ReflectionTestUtils.setField(p, "id", id);
        p.setCreatedByUserId(createdByUserId);
        return p;
    }
}
