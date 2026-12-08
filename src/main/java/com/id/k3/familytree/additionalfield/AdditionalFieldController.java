package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for managing user-defined additional person field definitions.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/additional-fields")
@Tag(name = "Additional Fields", description = "User-defined custom person field definitions")
public class AdditionalFieldController {

    private final AdditionalFieldService additionalFieldService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_ADDITIONAL_FIELD_WRITE')")
    @Operation(summary = "Create an additional field definition")
    public ResponseEntity<AdditionalFieldResponse> create(@Valid @RequestBody CreateAdditionalFieldRequest request) {
        AdditionalFieldResponse created = additionalFieldService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_ADDITIONAL_FIELD_READ')")
    @Operation(summary = "List all additional field definitions")
    public ResponseEntity<List<AdditionalFieldResponse>> listAll() {
        return ResponseEntity.ok(additionalFieldService.listAll());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_ADDITIONAL_FIELD_READ')")
    @Operation(summary = "Get an additional field definition by ID")
    public ResponseEntity<AdditionalFieldResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(additionalFieldService.getById(id));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_ADDITIONAL_FIELD_WRITE')")
    @Operation(summary = "Update an additional field definition")
    public ResponseEntity<AdditionalFieldResponse> update(
            @PathVariable Long id, @Valid @RequestBody UpdateAdditionalFieldRequest request) {
        return ResponseEntity.ok(additionalFieldService.update(id, request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_ADDITIONAL_FIELD_WRITE')")
    @Operation(summary = "Delete an additional field definition")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        additionalFieldService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
