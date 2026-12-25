package com.id.k3.familytree.importer.dto;

import com.id.k3.familytree.importer.ImportSource;
import java.util.List;

/**
 * Summary report returned after importing family tree data from an external source.
 */
public record ImportResultResponse(
        ImportSource source,
        int personsImported,
        int parentChildRelationshipsImported,
        int partnershipsImported,
        int additionalFieldDefinitionsCreated,
        int additionalFieldValuesImported,
        List<String> warnings) {}
