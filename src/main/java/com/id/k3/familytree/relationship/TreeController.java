package com.id.k3.familytree.relationship;

import com.id.k3.familytree.relationship.dto.FamilyTreeResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST endpoint for retrieving bounded multi-generation flat family graph payloads.
 */
@RequiredArgsConstructor
@RestController
public class TreeController {

    private final TreeService treeService;

    @GetMapping("/persons/{personId}/tree")
    @PreAuthorize("hasRole('ADMIN') or hasAuthority('ACCESS_TREE_READ')")
    public ResponseEntity<FamilyTreeResponse> getFamilyTree(
            @PathVariable Long personId,
            @RequestParam(required = false) Integer upDepth,
            @RequestParam(required = false) Integer downDepth) {
        return ResponseEntity.ok(treeService.getFamilyTree(personId, upDepth, downDepth));
    }
}
