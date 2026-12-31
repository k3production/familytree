package com.id.k3.familytree.user;

import com.id.k3.familytree.user.dto.CreateUserRequest;
import com.id.k3.familytree.user.dto.UpdateControllerAccessRequest;
import com.id.k3.familytree.user.dto.UpdatePasswordRequest;
import com.id.k3.familytree.user.dto.UpdateUserRequest;
import com.id.k3.familytree.user.dto.UserResponse;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * Admin and family-admin REST endpoints for managing application users and per-controller access settings.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/users")
@PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
@Tag(name = "Users", description = "User and per-module access management")
public class UserController {

    private final UserService userService;

    @PostMapping
    @Operation(summary = "Create a user")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    @Operation(summary = "List users (paginated, optionally filtered by familyId for global ADMIN)")
    public ResponseEntity<Page<UserResponse>> list(
            @RequestParam(required = false) Long familyId,
            @ParameterObject @PageableDefault(size = 20, sort = "id") Pageable pageable) {
        return ResponseEntity.ok(userService.list(familyId, pageable));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a user by ID")
    public ResponseEntity<UserResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(userService.getById(id));
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a user")
    public ResponseEntity<UserResponse> update(
            @PathVariable Long id, @Valid @RequestBody UpdateUserRequest request) {
        return ResponseEntity.ok(userService.update(id, request));
    }

    @PatchMapping("/{id}/controller-access")
    @Operation(summary = "Update per-module controller access levels for a user")
    public ResponseEntity<UserResponse> updateControllerAccess(
            @PathVariable Long id, @Valid @RequestBody UpdateControllerAccessRequest request) {
        return ResponseEntity.ok(userService.updateControllerAccess(id, request));
    }

    @PatchMapping("/{id}/password")
    @Operation(summary = "Update or reset a user's password")
    public ResponseEntity<Void> updatePassword(
            @PathVariable Long id, @Valid @RequestBody UpdatePasswordRequest request) {
        userService.updatePassword(id, request);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/unlock")
    @Operation(summary = "Unlock a user account and reset failed login attempts")
    public ResponseEntity<UserResponse> unlock(@PathVariable Long id) {
        return ResponseEntity.ok(userService.unlock(id));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a user")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        userService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
