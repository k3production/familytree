package com.id.k3.familytree.relationship;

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
    @Operation(summary = "Create a parent-child relationship")
    public ResponseEntity<ParentChildResponse> createParentChild(
            @Valid @RequestBody CreateParentChildRequest request) {
        ParentChildResponse created = relationshipService.createParentChild(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @DeleteMapping("/relationships/parent-child/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Delete a parent-child relationship")
    public ResponseEntity<Void> deleteParentChild(@PathVariable Long id) {
        relationshipService.deleteParentChild(id);
        return ResponseEntity.noContent().build();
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
    @Operation(summary = "Create a partnership relationship")
    public ResponseEntity<PartnershipResponse> createPartnership(
            @Valid @RequestBody CreatePartnershipRequest request) {
        PartnershipResponse created = relationshipService.createPartnership(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequestMapping(
            path = "/relationships/partnerships/{id}",
            method = {RequestMethod.PUT, RequestMethod.PATCH})
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Update a partnership's status or dates")
    public ResponseEntity<PartnershipResponse> updatePartnership(
            @PathVariable Long id, @Valid @RequestBody UpdatePartnershipRequest request) {
        return ResponseEntity.ok(relationshipService.updatePartnership(id, request));
    }

    @DeleteMapping("/relationships/partnerships/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_WRITE')")
    @Operation(summary = "Delete a partnership relationship")
    public ResponseEntity<Void> deletePartnership(@PathVariable Long id) {
        relationshipService.deletePartnership(id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/persons/{personId}/partnerships")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_RELATIONSHIP_READ')")
    @Operation(summary = "List a person's partnerships")
    public ResponseEntity<List<PartnershipResponse>> getPartnerships(@PathVariable Long personId) {
        return ResponseEntity.ok(relationshipService.getPartnerships(personId));
    }
}
