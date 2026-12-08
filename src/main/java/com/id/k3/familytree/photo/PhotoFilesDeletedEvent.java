package com.id.k3.familytree.photo;

import java.util.List;

/**
 * Domain event published when photo records are deleted so their binaries can be removed after commit.
 */
public record PhotoFilesDeletedEvent(List<String> storageKeys) {

    public PhotoFilesDeletedEvent {
        storageKeys = storageKeys == null ? List.of() : List.copyOf(storageKeys);
    }
}
