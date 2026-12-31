package com.id.k3.familytree.person;

import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.person.dto.CreatePersonRequest;
import com.id.k3.familytree.person.dto.PersonResponse;
import com.id.k3.familytree.person.dto.PersonSearchCriteria;
import com.id.k3.familytree.person.dto.UpdateOwnPrivacyRequest;
import com.id.k3.familytree.person.dto.UpdatePersonRequest;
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
 * REST endpoints for creating, retrieving, searching, updating, and deleting persons.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/persons")
@Tag(name = "Persons", description = "Person CRUD and paginated search")
public class PersonController {

    private final PersonService personService;

    @PostMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PERSON_WRITE')")
    @Operation(summary = "Create a person")
    public ResponseEntity<PersonResponse> create(@Valid @RequestBody CreatePersonRequest request) {
        PersonResponse created = personService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PERSON_READ')")
    @Operation(summary = "Get a person by ID")
    public ResponseEntity<PersonResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(personService.getById(id));
    }

    @PostMapping("/search")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PERSON_READ')")
    @Operation(summary = "Search persons with optional filters (paginated)")
    public ResponseEntity<Page<PersonResponse>> search(
            @RequestBody(required = false) PersonSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(personService.search(criteria, pageable));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PERSON_WRITE')")
    @Operation(summary = "Update a person (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> update(
            @PathVariable Long id, @Valid @RequestBody UpdatePersonRequest request) {
        return switch (personService.update(id, request)) {
            case MutationOutcome.Applied<PersonResponse> applied -> ResponseEntity.ok(applied.result());
            case MutationOutcome.PendingApproval<PersonResponse> pending -> {
                URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/change-requests/{id}")
                        .buildAndExpand(pending.changeRequest().id())
                        .toUri();
                yield ResponseEntity.accepted().location(location).body(pending.changeRequest());
            }
        };
    }

    @PatchMapping("/me/privacy")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Update the currently authenticated user's own linked person PII visibility")
    public ResponseEntity<PersonResponse> updateOwnPrivacy(
            @Valid @RequestBody UpdateOwnPrivacyRequest request) {
        return ResponseEntity.ok(personService.updateOwnPrivacy(request));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PERSON_WRITE')")
    @Operation(summary = "Delete a person (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> delete(@PathVariable Long id) {
        return switch (personService.delete(id)) {
            case MutationOutcome.Applied<Void> ignored -> ResponseEntity.noContent().build();
            case MutationOutcome.PendingApproval<Void> pending -> {
                URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                        .path("/change-requests/{id}")
                        .buildAndExpand(pending.changeRequest().id())
                        .toUri();
                yield ResponseEntity.accepted().location(location).body(pending.changeRequest());
            }
        };
    }
}
