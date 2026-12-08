package com.id.k3.familytree.photo;

import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

/**
 * Local filesystem implementation of {@link PhotoStorage} backed by a configured base directory.
 */
@Slf4j
@Component
public class LocalFilePhotoStorage implements PhotoStorage {

    private final Path rootDir;

    public LocalFilePhotoStorage(PhotoStorageProperties properties) {
        this.rootDir = Path.of(properties.baseDir()).toAbsolutePath().normalize();
    }

    @Override
    public void store(String storageKey, byte[] content) {
        Path target = resolveSafePath(storageKey);
        Path tempFile = null;
        try {
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            tempFile = Files.createTempFile(parent != null ? parent : rootDir, ".upload-", ".tmp");
            Files.write(tempFile, content);
            try {
                Files.move(tempFile, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
            }
            tempFile = null;
        } catch (IOException ex) {
            throw new PhotoStorageException("Failed to store photo for key: " + storageKey, ex);
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (IOException cleanupEx) {
                    log.warn("Failed to delete temporary upload file {}", tempFile, cleanupEx);
                }
            }
        }
    }

    @Override
    public Resource load(String storageKey) {
        Path target = resolveSafePath(storageKey);
        if (!Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Photo file not found in storage");
        }
        return new FileSystemResource(target);
    }

    @Override
    public void deleteIfExists(String storageKey) {
        try {
            Path target = resolveSafePath(storageKey);
            Files.deleteIfExists(target);
        } catch (IOException | PhotoStorageException ex) {
            log.warn("Failed to delete photo from storage key={}", storageKey, ex);
        }
    }

    private Path resolveSafePath(String storageKey) {
        if (storageKey == null || storageKey.isBlank() || storageKey.indexOf('\0') >= 0) {
            throw new PhotoStorageException("Invalid photo storage key");
        }
        Path relative = Path.of(storageKey);
        if (relative.isAbsolute()) {
            throw new PhotoStorageException("Storage key must be relative");
        }
        for (Path segment : relative) {
            if ("..".equals(segment.toString())) {
                throw new PhotoStorageException("Storage key must not contain parent directory traversal");
            }
        }
        Path resolved = rootDir.resolve(relative).normalize();
        if (!resolved.startsWith(rootDir) || resolved.equals(rootDir)) {
            throw new PhotoStorageException("Storage key resolves outside configured base directory");
        }
        return resolved;
    }
}
