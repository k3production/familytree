package com.id.k3.familytree.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import com.id.k3.familytree.photo.PhotoContentValidator.ValidatedPhoto;
import java.util.Set;
import org.junit.jupiter.api.Test;

class PhotoContentValidatorTest {

    private final PhotoContentValidator validator = new PhotoContentValidator(
            new PhotoStorageProperties("./data/photos", 1024, Set.of("image/jpeg", "image/png", "image/webp")));

    @Test
    void detectsJpegPngAndWebpFromMagicBytes() {
        byte[] jpeg = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00};
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00};
        byte[] webp = new byte[] {'R', 'I', 'F', 'F', 0x00, 0x00, 0x00, 0x00, 'W', 'E', 'B', 'P'};

        assertThat(validator.validate(jpeg)).isEqualTo(new ValidatedPhoto("image/jpeg", ".jpg"));
        assertThat(validator.validate(png)).isEqualTo(new ValidatedPhoto("image/png", ".png"));
        assertThat(validator.validate(webp)).isEqualTo(new ValidatedPhoto("image/webp", ".webp"));
    }

    @Test
    void rejectsEmptyOversizedOrUnknownFiles() {
        assertThatThrownBy(() -> validator.validate(new byte[0]))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("empty");

        byte[] tooLarge = new byte[1025];
        tooLarge[0] = (byte) 0xFF;
        tooLarge[1] = (byte) 0xD8;
        tooLarge[2] = (byte) 0xFF;
        assertThatThrownBy(() -> validator.validate(tooLarge))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("maximum allowed size");

        byte[] plainText = "not an image".getBytes();
        assertThatThrownBy(() -> validator.validate(plainText))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("Unsupported");
    }

    @Test
    void rejectsImageFormatNotInAllowedList() {
        PhotoContentValidator jpegOnly =
                new PhotoContentValidator(new PhotoStorageProperties("./data/photos", 1024, Set.of("image/jpeg")));
        byte[] png = new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        assertThatThrownBy(() -> jpegOnly.validate(png))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("image/png");
    }
}
