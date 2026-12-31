package com.id.k3.familytree.approval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.approval.dto.ReviewChangeRequestRequest;
import com.id.k3.familytree.approval.dto.StagedPhotoPayload;
import com.id.k3.familytree.common.ResourceConflictException;
import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.family.Family;
import com.id.k3.familytree.person.PersonService;
import com.id.k3.familytree.person.PersonSex;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
import com.id.k3.familytree.photo.PersonPhotoService;
import com.id.k3.familytree.photo.PhotoFilesDeletedEvent;
import com.id.k3.familytree.photo.PhotoStorage;
import com.id.k3.familytree.photo.dto.PhotoContent;
import com.id.k3.familytree.relationship.PartnershipStatus;
import com.id.k3.familytree.relationship.RelationshipService;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import com.id.k3.familytree.security.AppUserDetails;
import com.id.k3.familytree.security.FamilyContextService;
import com.id.k3.familytree.security.PiiAuditLogger;
import com.id.k3.familytree.user.AppUser;
import com.id.k3.familytree.user.FamilyMembership;
import com.id.k3.familytree.user.FamilyRole;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class ChangeRequestServiceTest {

    @Mock
    private ChangeRequestRepository changeRequestRepository;

    @Mock
    private ApprovalPolicyService approvalPolicyService;

    @Mock
    private FamilyContextService familyContextService;

    @Mock
    private PersonService personService;

    @Mock
    private RelationshipService relationshipService;

    @Mock
    private PersonPhotoService personPhotoService;

    @Mock
    private PhotoStorage photoStorage;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @Mock
    private PiiAuditLogger piiAuditLogger;

    private ObjectMapper objectMapper;
    private ChangeRequestService service;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
        lenient().when(familyContextService.requireCurrentFamilyId()).thenReturn(1L);
        ChangeRequestSubmissionService submissionService = new ChangeRequestSubmissionService(
                changeRequestRepository, familyContextService, objectMapper, piiAuditLogger);
        service = new ChangeRequestService(
                changeRequestRepository,
                approvalPolicyService,
                submissionService,
                familyContextService,
                personService,
                relationshipService,
                personPhotoService,
                photoStorage,
                eventPublisher,
                objectMapper,
                piiAuditLogger);
    }

    @Test
    void listScopesToOwnRequestsForRegularUserAndAllForAdmin() {
        mockActor(10L, "regular", false);
        when(approvalPolicyService.isAdmin()).thenReturn(false);
        ChangeRequest own = pendingRequest(100L, ChangeRequestType.PERSON_DELETE, 5L, null, 5L, null, null, 10L);
        when(changeRequestRepository.findFiltered(1L, ChangeRequestStatus.PENDING, null, 10L, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(own)));

        Page<ChangeRequestResponse> userPage =
                service.list(ChangeRequestStatus.PENDING, null, PageRequest.of(0, 20));
        assertThat(userPage.getTotalElements()).isEqualTo(1);

        when(approvalPolicyService.isAdmin()).thenReturn(true);
        when(changeRequestRepository.findFiltered(1L, null, null, null, PageRequest.of(0, 20)))
                .thenReturn(new PageImpl<>(List.of(own)));

        Page<ChangeRequestResponse> adminPage = service.list(null, null, PageRequest.of(0, 20));
        assertThat(adminPage.getTotalElements()).isEqualTo(1);
    }

    @Test
    void getByIdReturns404WhenRegularUserRequestsAnotherUsersChangeRequest() {
        mockActor(10L, "regular", false);
        when(approvalPolicyService.isAdmin()).thenReturn(false);
        when(changeRequestRepository.findByIdAndFamilyIdAndRequestedByUserId(99L, 1L, 10L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getById(99L)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void approveExecutesPersonUpdateAndMarksApproved() throws Exception {
        mockActor(1L, "admin", true);
        UpdatePersonRequest payload = new UpdatePersonRequest(
                "Updated Name", "1980-01-01", null, "Bali", PersonSex.M, null, null, null, null);
        ChangeRequest cr = pendingRequest(
                50L,
                ChangeRequestType.PERSON_UPDATE,
                20L,
                null,
                20L,
                objectMapper.writeValueAsString(payload),
                null,
                10L);
        when(changeRequestRepository.findByIdAndFamilyId(50L, 1L)).thenReturn(Optional.of(cr));
        when(changeRequestRepository.save(cr)).thenReturn(cr);

        ChangeRequestResponse response = service.approve(50L, new ReviewChangeRequestRequest("  Looks good  "));

        verify(personService).applyUpdate(eq(20L), eq(payload));
        assertThat(response.status()).isEqualTo(ChangeRequestStatus.APPROVED);
        assertThat(response.reviewedByUsername()).isEqualTo("admin");
        assertThat(response.reviewComment()).isEqualTo("Looks good");
        verify(piiAuditLogger).logChangeRequest("CHANGE_REQUEST_APPROVE", 50L, "PERSON_UPDATE", 20L, null);
    }

    @Test
    void approveExecutesRelationshipsAndPhotoActions() throws Exception {
        mockActor(1L, "admin", true);
        when(changeRequestRepository.save(any(ChangeRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        // PARENT_CHILD_CREATE
        CreateParentChildRequest pcReq = new CreateParentChildRequest(1L, 2L);
        ChangeRequest pcCr = pendingRequest(
                51L, ChangeRequestType.PARENT_CHILD_CREATE, 1L, 2L, null, objectMapper.writeValueAsString(pcReq), null, 10L);
        when(changeRequestRepository.findByIdAndFamilyId(51L, 1L)).thenReturn(Optional.of(pcCr));
        service.approve(51L, null);
        verify(relationshipService).applyCreateParentChild(pcReq);

        // PARTNERSHIP_CREATE
        CreatePartnershipRequest pReq =
                new CreatePartnershipRequest(1L, 2L, PartnershipStatus.SPOUSE, LocalDate.of(2020, 1, 1), null);
        ChangeRequest pCr = pendingRequest(
                52L, ChangeRequestType.PARTNERSHIP_CREATE, 1L, 2L, null, objectMapper.writeValueAsString(pReq), null, 10L);
        when(changeRequestRepository.findByIdAndFamilyId(52L, 1L)).thenReturn(Optional.of(pCr));
        service.approve(52L, null);
        verify(relationshipService).applyCreatePartnership(pReq);

        // PARTNERSHIP_UPDATE
        UpdatePartnershipRequest puReq =
                new UpdatePartnershipRequest(PartnershipStatus.EX_SPOUSE, LocalDate.of(2020, 1, 1), LocalDate.of(2025, 1, 1));
        ChangeRequest puCr = pendingRequest(
                53L, ChangeRequestType.PARTNERSHIP_UPDATE, 1L, 2L, 77L, objectMapper.writeValueAsString(puReq), null, 10L);
        when(changeRequestRepository.findByIdAndFamilyId(53L, 1L)).thenReturn(Optional.of(puCr));
        service.approve(53L, null);
        verify(relationshipService).applyUpdatePartnership(77L, puReq);

        // PHOTO_UPLOAD
        StagedPhotoPayload photoPayload = new StagedPhotoPayload("image/jpeg", 1024L, "a.jpg", "Cap", true);
        ChangeRequest photoCr = pendingRequest(
                54L,
                ChangeRequestType.PHOTO_UPLOAD,
                5L,
                null,
                null,
                objectMapper.writeValueAsString(photoPayload),
                "families/1/change-requests/abc.jpg",
                10L);
        when(changeRequestRepository.findByIdAndFamilyId(54L, 1L)).thenReturn(Optional.of(photoCr));
        ChangeRequestResponse photoRes = service.approve(54L, null);
        verify(personPhotoService).applyStagedPhotoUpload(5L, "families/1/change-requests/abc.jpg", photoPayload);
        assertThat(photoRes.stagedPhotoUrl()).isNull();
        assertThat(photoCr.getStagedPhotoStorageKey()).isNull();
    }

    @Test
    void rejectCleansUpStagedPhotoAndBlocksAlreadyReviewedRequests() throws Exception {
        mockActor(1L, "admin", true);
        StagedPhotoPayload photoPayload = new StagedPhotoPayload("image/jpeg", 100L, "a.jpg", null, true);
        ChangeRequest cr = pendingRequest(
                60L,
                ChangeRequestType.PHOTO_UPLOAD,
                5L,
                null,
                null,
                objectMapper.writeValueAsString(photoPayload),
                "families/1/change-requests/staged.jpg",
                10L);
        when(changeRequestRepository.findByIdAndFamilyId(60L, 1L)).thenReturn(Optional.of(cr));
        when(changeRequestRepository.save(cr)).thenReturn(cr);

        ChangeRequestResponse rejected = service.reject(60L, new ReviewChangeRequestRequest("Wrong photo"));

        assertThat(rejected.status()).isEqualTo(ChangeRequestStatus.REJECTED);
        assertThat(rejected.reviewComment()).isEqualTo("Wrong photo");
        verify(eventPublisher)
                .publishEvent(new PhotoFilesDeletedEvent(List.of("families/1/change-requests/staged.jpg")));

        // Second review attempt fails with 409 Conflict
        assertThatThrownBy(() -> service.approve(60L, null)).isInstanceOf(ResourceConflictException.class);
    }

    @Test
    void cancelBySubmitterMarksCancelledAndCleansUpStagedPhoto() throws Exception {
        mockActor(10L, "regular", false);
        when(approvalPolicyService.isAdmin()).thenReturn(false);
        ChangeRequest cr = pendingRequest(
                61L,
                ChangeRequestType.PHOTO_UPLOAD,
                5L,
                null,
                null,
                objectMapper.writeValueAsString(new StagedPhotoPayload("image/png", 50L, "x.png", null, true)),
                "families/1/change-requests/x.png",
                10L);
        when(changeRequestRepository.findByIdAndFamilyIdAndRequestedByUserId(61L, 1L, 10L))
                .thenReturn(Optional.of(cr));
        when(changeRequestRepository.save(cr)).thenReturn(cr);

        ChangeRequestResponse cancelled = service.cancel(61L);

        assertThat(cancelled.status()).isEqualTo(ChangeRequestStatus.CANCELLED);
        verify(eventPublisher).publishEvent(new PhotoFilesDeletedEvent(List.of("families/1/change-requests/x.png")));
    }

    @Test
    void loadStagedPhotoStreamsPendingPhotoAndRejectsNonPending() throws Exception {
        mockActor(1L, "admin", true);
        when(approvalPolicyService.isAdmin()).thenReturn(true);
        StagedPhotoPayload payload = new StagedPhotoPayload("image/jpeg", 3L, "p.jpg", null, true);
        ChangeRequest cr = pendingRequest(
                70L,
                ChangeRequestType.PHOTO_UPLOAD,
                5L,
                null,
                null,
                objectMapper.writeValueAsString(payload),
                "families/1/change-requests/p.jpg",
                10L);
        when(changeRequestRepository.findByIdAndFamilyId(70L, 1L)).thenReturn(Optional.of(cr));
        when(photoStorage.load("families/1/change-requests/p.jpg"))
                .thenReturn(new ByteArrayResource(new byte[] {1, 2, 3}));

        PhotoContent content = service.loadStagedPhoto(70L);
        assertThat(content.contentType()).isEqualTo("image/jpeg");
        assertThat(content.fileSize()).isEqualTo(3L);

        cr.setStatus(ChangeRequestStatus.APPROVED);
        assertThatThrownBy(() -> service.loadStagedPhoto(70L)).isInstanceOf(ResourceNotFoundException.class);
    }

    private void mockActor(Long userId, String username, boolean admin) {
        Family family = new Family("Test", null);
        ReflectionTestUtils.setField(family, "id", 1L);
        AppUser user = new AppUser(username, "hash", username, null, admin, true);
        ReflectionTestUtils.setField(user, "id", userId);
        AppUserDetails details = admin
                ? AppUserDetails.forGlobalAdmin(user, 1L)
                : AppUserDetails.forMembership(user, new FamilyMembership(user, family, FamilyRole.USER, null, Map.of()));
        lenient().when(familyContextService.getCurrentUserDetails()).thenReturn(Optional.of(details));
    }

    private ChangeRequest pendingRequest(
            Long id,
            ChangeRequestType type,
            Long targetPersonId,
            Long secondaryPersonId,
            Long targetEntityId,
            String payloadJson,
            String stagedKey,
            Long requesterId) {
        ChangeRequest cr = new ChangeRequest(
                1L,
                type,
                targetPersonId,
                secondaryPersonId,
                targetEntityId,
                payloadJson,
                stagedKey,
                requesterId,
                "user" + requesterId,
                Instant.parse("2026-01-01T00:00:00Z"));
        ReflectionTestUtils.setField(cr, "id", id);
        return cr;
    }
}
