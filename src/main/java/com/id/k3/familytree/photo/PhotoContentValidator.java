package com.id.k3.familytree.photo;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Validates uploaded photo size and detects canonical media type from file magic bytes.
 */
@RequiredArgsConstructor
@Component
public class PhotoContentValidator {

    private final PhotoStorageProperties properties;

    public ValidatedPhoto validate(byte[] content) {
        if (content == null || content.length == 0) {
            throw new DomainValidationException("Photo file must not be empty");
        }
        if (content.length > properties.maxFileSizeBytes()) {
            throw new DomainValidationException(
                    "Photo file exceeds maximum allowed size of " + properties.maxFileSizeBytes() + " bytes");
        }

        ValidatedPhoto detected = detectFromMagicBytes(content);
        if (detected == null) {
            throw new DomainValidationException(
                    "Unsupported or unrecognized image format. Allowed types: "
                            + String.join(", ", properties.allowedContentTypes()));
        }

        boolean allowed = properties.allowedContentTypes().stream()
                .map(type -> type.toLowerCase(Locale.ROOT))
                .anyMatch(type -> type.equals(detected.contentType()));
        if (!allowed) {
            throw new DomainValidationException("Image type '" + detected.contentType() + "' is not allowed");
        }
        return detected;
    }

    private ValidatedPhoto detectFromMagicBytes(byte[] bytes) {
        if (isJpeg(bytes)) {
            return new ValidatedPhoto("image/jpeg", ".jpg");
        }
        if (isPng(bytes)) {
            return new ValidatedPhoto("image/png", ".png");
        }
        if (isWebp(bytes)) {
            return new ValidatedPhoto("image/webp", ".webp");
        }
        return null;
    }

    private boolean isJpeg(byte[] b) {
        return b.length >= 3
                && (b[0] & 0xFF) == 0xFF
                && (b[1] & 0xFF) == 0xD8
                && (b[2] & 0xFF) == 0xFF;
    }

    private boolean isPng(byte[] b) {
        return b.length >= 8
                && (b[0] & 0xFF) == 0x89
                && b[1] == 0x50
                && b[2] == 0x4E
                && b[3] == 0x47
                && b[4] == 0x0D
                && b[5] == 0x0A
                && b[6] == 0x1A
                && b[7] == 0x0A;
    }

    private boolean isWebp(byte[] b) {
        return b.length >= 12
                && b[0] == 'R'
                && b[1] == 'I'
                && b[2] == 'F'
                && b[3] == 'F'
                && b[8] == 'W'
                && b[9] == 'E'
                && b[10] == 'B'
                && b[11] == 'P';
    }

    public record ValidatedPhoto(String contentType, String extension) {}
}
