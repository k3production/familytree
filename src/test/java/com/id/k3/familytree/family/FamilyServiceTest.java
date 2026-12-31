package com.id.k3.familytree.family;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.id.k3.familytree.additionalfield.AdditionalFieldDefinitionRepository;
import com.id.k3.familytree.approval.ChangeRequestRepository;
import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.dto.CreateFamilyRequest;
import com.id.k3.familytree.family.dto.FamilyResetResponse;
import com.id.k3.familytree.family.dto.FamilyResponse;
import com.id.k3.familytree.family.dto.UpdateFamilyRequest;
import com.id.k3.familytree.person.PersonAdditionalFieldValueRepository;
import com.id.k3.familytree.person.PersonRepository;
import com.id.k3.familytree.photo.PersonPhotoRepository;
import com.id.k3.familytree.photo.PhotoFilesDeletedEvent;
import com.id.k3.familytree.relationship.ParentChildRelationshipRepository;
import com.id.k3.familytree.relationship.PartnershipRelationshipRepository;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.user.FamilyMembershipRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class FamilyServiceTest {

    @Mock
    private FamilyRepository familyRepository;

    @Mock
    private PersonRepository personRepository;

    @Mock
    private PersonAdditionalFieldValueRepository personAdditionalFieldValueRepository;

    @Mock
    private PersonPhotoRepository personPhotoRepository;

    @Mock
    private ParentChildRelationshipRepository parentChildRelationshipRepository;

    @Mock
    private PartnershipRelationshipRepository partnershipRelationshipRepository;

    @Mock
    private FamilyMembershipRepository membershipRepository;

    @Mock
    private AdditionalFieldDefinitionRepository additionalFieldDefinitionRepository;

    @Mock
    private ChangeRequestRepository changeRequestRepository;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    private FamilyService familyService;

    @BeforeEach
    void setUp() {
        lenient().when(familyContextService.isGlobalAdmin()).thenReturn(true);
        FamilyMapper mapper = Mappers.getMapper(FamilyMapper.class);
        familyService = new FamilyService(
                familyRepository,
                personRepository,
                personAdditionalFieldValueRepository,
                personPhotoRepository,
                parentChildRelationshipRepository,
                partnershipRelationshipRepository,
                membershipRepository,
                additionalFieldDefinitionRepository,
                changeRequestRepository,
                mapper,
                familyContextService,
                eventPublisher,
                piiAuditLogger);
    }

    @Test
    void createTrimsFieldsAndRejectsDuplicateName() {
        when(familyRepository.existsByNameIgnoreCase("Surata Family")).thenReturn(false);
        when(familyRepository.save(any(Family.class))).thenAnswer(inv -> {
            Family saved = inv.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 1L);
            return saved;
        });

        FamilyResponse created = familyService.create(new CreateFamilyRequest("  Surata Family  ", "  Bali  "));
        assertThat(created.id()).isEqualTo(1L);
        assertThat(created.name()).isEqualTo("Surata Family");
        assertThat(created.description()).isEqualTo("Bali");

        when(familyRepository.existsByNameIgnoreCase("Surata Family")).thenReturn(true);
        assertThatThrownBy(() -> familyService.create(new CreateFamilyRequest("Surata Family", null)))
                .isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void familyAdminCanReadAndUpdateOwnFamilyButNotOtherFamilies() {
        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);

        Family own = new Family("Family A", "Desc");
        ReflectionTestUtils.setField(own, "id", 1L);
        when(familyRepository.findById(1L)).thenReturn(Optional.of(own));
        when(familyRepository.findById(1L, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(own), PageRequest.of(0, 20), 1));
        when(familyRepository.existsByNameIgnoreCaseAndIdNot("Family A Updated", 1L)).thenReturn(false);
        when(familyRepository.save(own)).thenReturn(own);

        Page<FamilyResponse> page = familyService.list(PageRequest.of(0, 20));
        assertThat(page.getTotalElements()).isEqualTo(1);

        FamilyResponse fetched = familyService.getById(1L);
        assertThat(fetched.name()).isEqualTo("Family A");

        FamilyResponse updated = familyService.update(1L, new UpdateFamilyRequest("Family A Updated", "New"));
        assertThat(updated.name()).isEqualTo("Family A Updated");

        assertThatThrownBy(() -> familyService.getById(2L)).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> familyService.update(2L, new UpdateFamilyRequest("X", null)))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void deleteBlocksWhenFamilyStillHasDataAndDeletesWhenEmpty() {
        Family family = new Family("Empty", null);
        ReflectionTestUtils.setField(family, "id", 5L);
        when(familyRepository.findById(5L)).thenReturn(Optional.of(family));
        when(personRepository.existsByFamilyId(5L)).thenReturn(true);

        assertThatThrownBy(() -> familyService.delete(5L))
                .isInstanceOf(DomainValidationException.class);

        when(personRepository.existsByFamilyId(5L)).thenReturn(false);
        when(membershipRepository.existsByFamilyId(5L)).thenReturn(false);
        when(additionalFieldDefinitionRepository.existsByFamilyId(5L)).thenReturn(false);
        when(changeRequestRepository.existsByFamilyId(5L)).thenReturn(false);

        familyService.delete(5L);
        verify(familyRepository).delete(family);
    }

    @Test
    void resetFamilyDataDeletesFamilyRecordsUnlinksMembershipsAndPublishesPhotoCleanup() {
        Family family = new Family("Reset Family", null);
        ReflectionTestUtils.setField(family, "id", 7L);
        when(familyRepository.findById(7L)).thenReturn(Optional.of(family));
        when(personPhotoRepository.findStorageKeysByFamilyId(7L)).thenReturn(List.of("families/7/persons/1/a.jpg"));
        when(changeRequestRepository.findStagedPhotoStorageKeysByFamilyId(7L))
                .thenReturn(List.of("families/7/change-requests/b.jpg"));
        when(changeRequestRepository.deleteByFamilyId(7L)).thenReturn(2);
        when(personPhotoRepository.deleteByFamilyId(7L)).thenReturn(1);
        when(parentChildRelationshipRepository.deleteByFamilyId(7L)).thenReturn(4);
        when(partnershipRelationshipRepository.deleteByFamilyId(7L)).thenReturn(3);
        when(membershipRepository.unlinkPersonsByFamilyId(7L)).thenReturn(2);
        when(personRepository.deleteByFamilyId(7L)).thenReturn(5);
        when(additionalFieldDefinitionRepository.deleteByFamilyId(7L)).thenReturn(6);

        FamilyResetResponse result = familyService.resetFamilyData(7L);

        assertThat(result).isEqualTo(new FamilyResetResponse(7L, 5, 4, 3, 6, 1, 2, 2));
        verify(personAdditionalFieldValueRepository).deleteByFamilyId(7L);
        verify(eventPublisher)
                .publishEvent(new PhotoFilesDeletedEvent(
                        List.of("families/7/persons/1/a.jpg", "families/7/change-requests/b.jpg")));
        verify(piiAuditLogger).logFamilyReset(7L, 5, 2);

        when(familyContextService.isGlobalAdmin()).thenReturn(false);
        when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        assertThatThrownBy(() -> familyService.resetFamilyData(7L)).isInstanceOf(ResourceNotFoundException.class);
    }
}
