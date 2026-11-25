package com.id.k3.familytree.additionalfield;

import com.id.k3.familytree.additionalfield.dto.AdditionalFieldResponse;
import com.id.k3.familytree.additionalfield.dto.CreateAdditionalFieldRequest;
import com.id.k3.familytree.additionalfield.dto.UpdateAdditionalFieldRequest;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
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
public class AdditionalFieldController {

    private final AdditionalFieldService additionalFieldService;

    @PostMapping
    public ResponseEntity<AdditionalFieldResponse> create(@Valid @RequestBody CreateAdditionalFieldRequest request) {
        AdditionalFieldResponse created = additionalFieldService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping
    public ResponseEntity<List<AdditionalFieldResponse>> listAll() {
        return ResponseEntity.ok(additionalFieldService.listAll());
    }

    @GetMapping("/{id}")
    public ResponseEntity<AdditionalFieldResponse> getById(@PathVariable Long id) {
        return ResponseEntity.ok(additionalFieldService.getById(id));
    }

    @PutMapping("/{id}")
    public ResponseEntity<AdditionalFieldResponse> update(
            @PathVariable Long id, @Valid @RequestBody UpdateAdditionalFieldRequest request) {
        return ResponseEntity.ok(additionalFieldService.update(id, request));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        additionalFieldService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
