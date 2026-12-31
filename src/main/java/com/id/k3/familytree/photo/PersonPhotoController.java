package com.id.k3.familytree.photo;

import com.id.k3.familytree.approval.MutationOutcome;
import com.id.k3.familytree.photo.dto.PersonPhotoResponse;
import com.id.k3.familytree.photo.dto.PhotoContent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * REST endpoints for uploading, listing, streaming, and deleting person photos.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/persons/{personId}/photos")
@Tag(name = "Person Photos", description = "Upload, list, download, and manage person photos")
public class PersonPhotoController {

    private static final CacheControl PHOTO_CACHE_CONTROL =
            CacheControl.noStore().cachePrivate();

    private final PersonPhotoService personPhotoService;

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PHOTO_WRITE')")
    @Operation(summary = "Upload a photo for a person (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> upload(
            @PathVariable Long personId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "caption", required = false) String caption,
            @RequestParam(value = "primary", required = false) Boolean primary) {
        return switch (personPhotoService.upload(personId, file, caption, primary)) {
            case MutationOutcome.Applied<PersonPhotoResponse> applied -> {
                URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                        .path("/{photoId}")
                        .buildAndExpand(applied.result().id())
                        .toUri();
                yield ResponseEntity.created(location).body(applied.result());
            }
            case MutationOutcome.PendingApproval<PersonPhotoResponse> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PHOTO_READ')")
    @Operation(summary = "List photo metadata for a person")
    public ResponseEntity<List<PersonPhotoResponse>> list(@PathVariable Long personId) {
        return ResponseEntity.ok(personPhotoService.listByPerson(personId));
    }

    @GetMapping("/{photoId}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PHOTO_READ')")
    @Operation(summary = "Download a person's photo binary")
    public ResponseEntity<Resource> download(@PathVariable Long personId, @PathVariable Long photoId) {
        PhotoContent content = personPhotoService.loadContent(personId, photoId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(content.contentType()))
                .contentLength(content.fileSize())
                .cacheControl(PHOTO_CACHE_CONTROL)
                .eTag(content.eTag())
                .body(content.resource());
    }

    @PatchMapping("/{photoId}/primary")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PHOTO_WRITE')")
    @Operation(summary = "Set a photo as the person's primary photo (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> setPrimary(
            @PathVariable Long personId, @PathVariable Long photoId) {
        return switch (personPhotoService.setPrimary(personId, photoId)) {
            case MutationOutcome.Applied<PersonPhotoResponse> applied -> ResponseEntity.ok(applied.result());
            case MutationOutcome.PendingApproval<PersonPhotoResponse> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    @DeleteMapping("/{photoId}")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_PHOTO_WRITE')")
    @Operation(summary = "Delete a person's photo (returns 202 Accepted if admin approval is required)")
    public ResponseEntity<?> delete(@PathVariable Long personId, @PathVariable Long photoId) {
        return switch (personPhotoService.delete(personId, photoId)) {
            case MutationOutcome.Applied<Void> ignored -> ResponseEntity.noContent().build();
            case MutationOutcome.PendingApproval<Void> pending ->
                    pendingResponse(pending.changeRequest().id(), pending.changeRequest());
        };
    }

    private ResponseEntity<?> pendingResponse(Long changeRequestId, Object body) {
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/change-requests/{id}")
                .buildAndExpand(changeRequestId)
                .toUri();
        return ResponseEntity.accepted().location(location).body(body);
    }
}
