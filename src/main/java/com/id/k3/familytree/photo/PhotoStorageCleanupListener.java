package com.id.k3.familytree.photo;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Synchronizes physical photo file cleanup with database transaction outcomes.
 */
@Slf4j
@RequiredArgsConstructor
@Component
public class PhotoStorageCleanupListener {

    private final PhotoStorage photoStorage;

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onPhotosDeleted(PhotoFilesDeletedEvent event) {
        for (String storageKey : event.storageKeys()) {
            photoStorage.deleteIfExists(storageKey);
            log.debug("Cleaned up deleted photo storageKey={}", storageKey);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_ROLLBACK)
    public void onPhotoUploadRolledBack(PhotoFileStoredEvent event) {
        if (event.storageKey() != null) {
            photoStorage.deleteIfExists(event.storageKey());
            log.warn("Cleaned up orphaned photo after transaction rollback storageKey={}", event.storageKey());
        }
    }
}
