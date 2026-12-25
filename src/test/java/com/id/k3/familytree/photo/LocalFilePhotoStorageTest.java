package com.id.k3.familytree.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.id.k3.familytree.common.ResourceNotFoundException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import java.nio.file.Path;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;

class LocalFilePhotoStorageTest {

    @TempDir
    Path tempDir;

    private LocalFilePhotoStorage createStorage() {
        return new LocalFilePhotoStorage(
                new PhotoStorageProperties(tempDir.toString(), 1024, Set.of("image/jpeg")));
    }

    @Test
    void storesLoadsAndDeletesPhotoWithinBaseDirectory() throws Exception {
        LocalFilePhotoStorage storage = createStorage();
        byte[] bytes = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x01};
        String key = "persons/42/avatar.jpg";

        storage.store(key, bytes);
        Resource loaded = storage.load(key);

        assertThat(loaded.exists()).isTrue();
        assertThat(loaded.getContentAsByteArray()).isEqualTo(bytes);

        storage.deleteIfExists(key);
        assertThatThrownBy(() -> storage.load(key)).isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void rejectsPathTraversalAndAbsoluteKeys() {
        LocalFilePhotoStorage storage = createStorage();
        byte[] bytes = {1, 2, 3};

        assertThatThrownBy(() -> storage.store("../escape.jpg", bytes))
                .isInstanceOf(PhotoStorageException.class);
        assertThatThrownBy(() -> storage.store("persons/1/../../escape.jpg", bytes))
                .isInstanceOf(PhotoStorageException.class);
        String absoluteKey = tempDir.resolve("abs.jpg").toAbsolutePath().toString();
        assertThatThrownBy(() -> storage.store(absoluteKey, bytes))
                .isInstanceOf(PhotoStorageException.class);
    }
}
