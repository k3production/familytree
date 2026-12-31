package com.id.k3.familytree.approval;

import com.id.k3.familytree.approval.dto.ChangeRequestResponse;
import com.id.k3.familytree.approval.dto.ReviewChangeRequestRequest;
import com.id.k3.familytree.photo.dto.PhotoContent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoints for listing, inspecting, approving, rejecting, and cancelling change requests.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/change-requests")
@Tag(name = "Change Requests", description = "Admin approval workflow for person, relationship, and photo changes")
public class ChangeRequestController {

    private static final CacheControl PHOTO_CACHE_CONTROL =
            CacheControl.noStore().cachePrivate();

    private final ChangeRequestService changeRequestService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "List change requests (all family requests for admins; own requests for regular users)")
    public ResponseEntity<Page<ChangeRequestResponse>> list(
            @RequestParam(required = false) ChangeRequestStatus status,
            @RequestParam(required = false) ChangeRequestType type,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
                    Pageable pageable) {
        return ResponseEntity.ok(changeRequestService.list(status, type, pageable));
    }

    @GetMapping("/{id}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Get a change request by ID")
    public ResponseEntity<ChangeRequestResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(changeRequestService.getById(id));
    }

    @GetMapping("/{id}/staged-photo")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Preview the staged photo binary for a pending PHOTO_UPLOAD change request")
    public ResponseEntity<Resource> downloadStagedPhoto(@PathVariable Long id) {
        PhotoContent content = changeRequestService.loadStagedPhoto(id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .contentLength(content.fileSize())
                .cacheControl(PHOTO_CACHE_CONTROL)
                .eTag(content.eTag())
                .body(content.resource());
    }

    @PostMapping("/{id}/approve")
    @PreAuthorize("hasRole('ADMIN') or hasRole('FAMILY_ADMIN')")
    @Operation(summary = "Approve a pending change request and apply the change")
    public ResponseEntity<ChangeRequestResponse> approve(
            @PathVariable Long id, @Valid @RequestBody(required = false) ReviewChangeRequestRequest request) {
        return ResponseEntity.ok(changeRequestService.approve(id, request));
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN') or hasRole('FAMILY_ADMIN')")
    @Operation(summary = "Reject a pending change request")
    public ResponseEntity<ChangeRequestResponse> reject(
            @PathVariable Long id, @Valid @RequestBody(required = false) ReviewChangeRequestRequest request) {
        return ResponseEntity.ok(changeRequestService.reject(id, request));
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Cancel a pending change request (submitter or admin)")
    public ResponseEntity<ChangeRequestResponse> cancel(@PathVariable Long id) {
        return ResponseEntity.ok(changeRequestService.cancel(id));
    }
}
