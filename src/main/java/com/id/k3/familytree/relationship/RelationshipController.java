package com.id.k3.familytree.relationship;

import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.relationship.dto.CreateParentChildRequest;
import com.id.k3.familytree.relationship.dto.CreatePartnershipRequest;
import com.id.k3.familytree.relationship.dto.ParentChildResponse;
import com.id.k3.familytree.relationship.dto.PartnershipResponse;
import com.id.k3.familytree.relationship.dto.UpdatePartnershipRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for managing parent-child and spouse/ex-spouse relationships.
 */
@RequiredArgsConstructor
@RestController
@Tag(name = "Relationships", description = "Parent-child and partnership relationships")
public class RelationshipController {

    private final RelationshipService relationshipService;

    @PostMapping("/relationships/parent-child")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Create a parent-child relationship (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> createParentChild(
            @Valid @RequestBody CreateParentChildRequest request) {
        return switch (relationshipService.createParentChild(request)) {
            case MutationOutcome.Applied<ParentChildResponse> applied -> {
                URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(applied.result().id())
                        .toUri();
                yield ResponseEntity.created(location).body(applied.result());
            }
            case MutationOutcome.PendingApproval<ParentChildResponse> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @DeleteMapping("/relationships/parent-child/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Delete a parent-child relationship (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> deleteParentChild(@PathVariable Long id) {
        return switch (relationshipService.deleteParentChild(id)) {
            case MutationOutcome.Applied<Void> ignored -> ResponseEntity.noContent().build();
            case MutationOutcome.PendingApproval<Void> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @GetMapping("/persons/{personId}/parents")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_READ')")
    @Operation(summary = "List a person's parents")
    public ResponseEntity<List<ParentChildResponse>> getParents(@PathVariable Long personId) {
        return ResponseEntity.ok(relationshipService.getParents(personId));
    }

    @GetMapping("/persons/{personId}/children")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_READ')")
    @Operation(summary = "List a person's children")
    public ResponseEntity<List<ParentChildResponse>> getChildren(@PathVariable Long personId) {
        return ResponseEntity.ok(relationshipService.getChildren(personId));
    }

    @GetMapping("/persons/{personId}/siblings")
    @PreAuthorize("hasRole('ADMIN') or (hasAuthority('ACCESS_RELATIONSHIP_READ') and hasAuthority('ACCESS_PERSON_READ'))")
    @Operation(summary = "List a person's siblings")
    public ResponseEntity<List<PersonResponse>> getSiblings(@PathVariable Long personId) {
        return ResponseEntity.ok(relationshipService.getSiblings(personId));
    }

    @PostMapping("/relationships/partnerships")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Create a partnership relationship (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> createPartnership(
            @Valid @RequestBody CreatePartnershipRequest request) {
        return switch (relationshipService.createPartnership(request)) {
            case MutationOutcome.Applied<PartnershipResponse> applied -> {
                URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{id}")
                        .buildAndExpand(applied.result().id())
                        .toUri();
                yield ResponseEntity.created(location).body(applied.result());
            }
            case MutationOutcome.PendingApproval<PartnershipResponse> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @RequestMapping(
            path = "/relationships/partnerships/{id}",
            method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Update a partnership's status or dates (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> updatePartnership(
            @PathVariable Long id, @Valid @RequestBody UpdatePartnershipRequest request) {
        return switch (relationshipService.updatePartnership(id, request)) {
            case MutationOutcome.Applied<PartnershipResponse> applied -> ResponseEntity.ok(applied.result());
            case MutationOutcome.PendingApproval<PartnershipResponse> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @DeleteMapping("/relationships/partnerships/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Delete a partnership relationship (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> deletePartnership(@PathVariable Long id) {
        return switch (relationshipService.deletePartnership(id)) {
            case MutationOutcome.Applied<Void> ignored -> ResponseEntity.noContent().build();
            case MutationOutcome.PendingApproval<Void> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @GetMapping("/persons/{personId}/partnerships")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_READ')")
    @Operation(summary = "List a person's partnerships")
    public ResponseEntity<List<PartnershipResponse>> getPartnerships(@PathVariable Long personId) {
        return ResponseEntity.ok(relationshipService.getPartnerships(personId));
    }

    private ResponseEntity<?> pendingResponse(Long changeRequestId, Object body) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/change-requests/{id}")
                .buildAndExpand(changeRequestId)
                .toUri();
        return ResponseEntity.accepted().location(location).body(body);
    }
}
