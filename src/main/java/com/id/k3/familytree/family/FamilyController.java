package com.id.k3.familytree.family;

import com.id.k3.familytree.family.dto.CreateFamilyRequest;
import com.id.k3.familytree.family.dto.FamilyResetResponse;
import com.id.k3.familytree.family.dto.FamilyResponse;
import com.id.k3.familytree.family.dto.UpdateFamilyRequest;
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
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for managing family tenants.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/families")
@Tag(name = "Families", description = "Family tenant management")
public class FamilyController {

    private final FamilyService familyService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a family (global ADMIN only)")
    public ResponseEntity<FamilyResponse> create(@Valid @RequestBody CreateFamilyRequest request) {
        FamilyResponse created = familyService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "List families (all for ADMIN, own family for FAMILY_ADMIN)")
    public ResponseEntity<Page<FamilyResponse>> list(
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(familyService.list(pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Get a family by ID")
    public ResponseEntity<FamilyResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(familyService.getById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Update a family")
    public ResponseEntity<FamilyResponse> update(
            @PathVariable Long id, @Valid @RequestBody UpdateFamilyRequest request) {
        return ResponseEntity.ok(familyService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an empty family (global ADMIN only)")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        familyService.delete(id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/reset")
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Reset all tree data for a family while preserving the family and user memberships")
    public ResponseEntity<FamilyResetResponse> reset(@PathVariable Long id) {
        return ResponseEntity.ok(familyService.resetFamilyData(id));
    }
}
