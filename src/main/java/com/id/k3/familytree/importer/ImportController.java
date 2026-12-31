package com.id.k3.familytree.importer;

import com.id.k3.familytree.importer.dto.ImportResultResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * REST endpoints for importing family tree data from external applications.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/imports")
@Tag(name = "Imports", description = "Import family tree data from external applications")
public class ImportController {

    private final FamTreeImportService famTreeImportService;

    @PostMapping(value = "/famtree", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAnyRole('ADMIN', 'FAMILY_ADMIN')")
    @Operation(summary = "Import data from FamTree DOS files (*.nam, *.gen, *.dat)")
    public ResponseEntity<ImportResultResponse> importFamTree(
            @RequestParam("namFile") MultipartFile namFile,
            @RequestParam("genFile") MultipartFile genFile,
            @RequestParam("datFile") MultipartFile datFile,
            @RequestParam(value = "resetBeforeImport", defaultValue = "false") boolean resetBeforeImport) {
        return ResponseEntity.ok(famTreeImportService.importData(namFile, genFile, datFile, resetBeforeImport));
    }
}
