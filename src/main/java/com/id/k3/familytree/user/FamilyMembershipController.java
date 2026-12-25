package com.id.k3.familytree.user;

import com.id.k3.familytree.user.dto.CreateFamilyMembershipRequest;
import com.id.k3.familytree.user.dto.FamilyMembershipResponse;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdateFamilyMembershipRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for managing user memberships within a family.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/families/{familyId}/memberships")
@Tag(name = "Family Memberships", description = "Manage user memberships, family roles, and module access within a family")
public class FamilyMembershipController {

    private final FamilyMembershipService membershipService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Link an existing user to a family (global ADMIN only)")
    public ResponseEntity<FamilyMembershipResponse> create(
            @PathVariable Long familyId, @Valid @RequestBody CreateFamilyMembershipRequest request) {
        FamilyMembershipResponse created = membershipService.create(familyId, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{membershipId}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "List memberships in a family (paginated)")
    public ResponseEntity<Page<FamilyMembershipResponse>> list(
            @PathVariable Long familyId,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(membershipService.listByFamily(familyId, pageable));
    }

    @GetMapping("/{membershipId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Get a family membership by ID")
    public ResponseEntity<FamilyMembershipResponse> getById(
            @PathVariable Long familyId, @PathVariable Long membershipId) {
        return ResponseEntity.ok(membershipService.getById(familyId, membershipId));
    }

    @PutMapping("/{membershipId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Update a family membership's role, linked person, and module access")
    public ResponseEntity<FamilyMembershipResponse> update(
            @PathVariable Long familyId,
            @PathVariable Long membershipId,
            @Valid @RequestBody UpdateFamilyMembershipRequest request) {
        return ResponseEntity.ok(membershipService.update(familyId, membershipId, request));
    }

    @PatchMapping("/{membershipId}/controller-access")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Update per-module controller access for a family membership")
    public ResponseEntity<FamilyMembershipResponse> updateControllerAccess(
            @PathVariable Long familyId,
            @PathVariable Long membershipId,
            @Valid @RequestBody UpdateControllerAccessRequest request) {
        return ResponseEntity.ok(membershipService.updateControllerAccess(familyId, membershipId, request));
    }

    @DeleteMapping("/{membershipId}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Remove a user's membership from a family")
    public ResponseEntity<Void> delete(@PathVariable Long familyId, @PathVariable Long membershipId) {
        membershipService.delete(familyId, membershipId);
        return ResponseEntity.noContent().build();
    }
}
