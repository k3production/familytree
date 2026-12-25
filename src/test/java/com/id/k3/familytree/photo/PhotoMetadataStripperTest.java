package com.id.k3.familytree.photo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.zip.CRC32;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class PhotoMetadataStripperTest {

    private final PhotoMetadataStripper stripper = new PhotoMetadataStripper(
            new PhotoStorageProperties("./data/photos", 1024 * 1024, Set.of("image/jpeg", "image/png", "image/webp")));

    @Test
    void stripsExifSegmentFromJpeg() throws Exception {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream baseOut = new ByteArrayOutputStream();
        ImageIO.write(img, "jpg", baseOut);
        byte[] baseJpeg = baseOut.toByteArray();

        // Inject an APP1 EXIF segment containing a GPS marker string right after SOI (FF D8)
        byte[] exifPayload = "Exif\0\0GPS_SECRET_COORDS".getBytes(StandardCharsets.US_ASCII);
        ByteArrayOutputStream withExif = new ByteArrayOutputStream();
        withExif.write(baseJpeg, 0, 2); // SOI
        withExif.write(0xFF);
        withExif.write(0xE1); // APP1
        int segmentLength = exifPayload.length + 2;
        withExif.write((segmentLength >> 8) & 0xFF);
        withExif.write(segmentLength & 0xFF);
        withExif.write(exifPayload);
        withExif.write(baseJpeg, 2, baseJpeg.length - 2);

        byte[] dirty = withExif.toByteArray();
        assertThat(new String(dirty, StandardCharsets.ISO_8859_1)).contains("GPS_SECRET_COORDS");

        byte[] cleaned = stripper.stripMetadata(dirty, "image/jpeg");

        assertThat(new String(cleaned, StandardCharsets.ISO_8859_1)).doesNotContain("GPS_SECRET_COORDS");
        assertThat(ImageIO.read(new ByteArrayInputStream(cleaned))).isNotNull();
    }

    @Test
    void stripsTextMetadataFromPng() throws Exception {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream baseOut = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baseOut);
        byte[] basePng = baseOut.toByteArray();

        // Insert a valid PNG tEXt chunk right before IEND (last 12 bytes)
        byte[] textData = "Camera\0SecretDeviceGPS".getBytes(StandardCharsets.ISO_8859_1);
        ByteArrayOutputStream chunk = new ByteArrayOutputStream();
        chunk.write(ByteBuffer.allocate(4).putInt(textData.length).array());
        byte[] typeBytes = "tEXt".getBytes(StandardCharsets.US_ASCII);
        chunk.write(typeBytes);
        chunk.write(textData);
        CRC32 crc = new CRC32();
        crc.update(typeBytes);
        crc.update(textData);
        chunk.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());

        ByteArrayOutputStream withText = new ByteArrayOutputStream();
        withText.write(basePng, 0, basePng.length - 12);
        withText.write(chunk.toByteArray());
        withText.write(basePng, basePng.length - 12, 12);

        byte[] dirty = withText.toByteArray();
        assertThat(new String(dirty, StandardCharsets.ISO_8859_1)).contains("SecretDeviceGPS");

        byte[] cleaned = stripper.stripMetadata(dirty, "image/png");

        assertThat(new String(cleaned, StandardCharsets.ISO_8859_1)).doesNotContain("SecretDeviceGPS");
        assertThat(ImageIO.read(new ByteArrayInputStream(cleaned))).isNotNull();
    }

    @Test
    void stripsExifAndXmpChunksFromWebpAndClearsVp8xFlags() {
        byte[] vp8xPayload = new byte[10];
        vp8xPayload[0] = (byte) (0x10 | 0x08 | 0x04); // Alpha + EXIF + XMP flags
        byte[] vp8Payload = new byte[] {1, 2, 3, 4};
        byte[] exifPayload = "GPS_WEBP_SECRET".getBytes(StandardCharsets.US_ASCII);
        byte[] xmpPayload = "<xmp>SECRET</xmp>".getBytes(StandardCharsets.US_ASCII);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeRiffChunk(body, "VP8X", vp8xPayload);
        writeRiffChunk(body, "VP8 ", vp8Payload);
        writeRiffChunk(body, "EXIF", exifPayload);
        writeRiffChunk(body, "XMP ", xmpPayload);

        byte[] bodyBytes = body.toByteArray();
        ByteBuffer webp = ByteBuffer.allocate(12 + bodyBytes.length).order(ByteOrder.LITTLE_ENDIAN);
        webp.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        webp.putInt(4 + bodyBytes.length);
        webp.put("WEBP".getBytes(StandardCharsets.US_ASCII));
        webp.put(bodyBytes);

        byte[] cleaned = stripper.stripMetadata(webp.array(), "image/webp");
        String cleanedText = new String(cleaned, StandardCharsets.ISO_8859_1);

        assertThat(cleanedText).startsWith("RIFF");
        assertThat(cleanedText).contains("WEBP");
        assertThat(cleanedText).contains("VP8 ");
        assertThat(cleanedText).doesNotContain("GPS_WEBP_SECRET");
        assertThat(cleanedText).doesNotContain("EXIF");
        assertThat(cleanedText).doesNotContain("XMP ");
        // VP8X chunk starts at offset 12, payload byte 0 is at offset 20 -> EXIF (0x08) & XMP (0x04) cleared, Alpha (0x10) preserved
        assertThat(cleaned[20]).isEqualTo((byte) 0x10);
    }

    @Test
    void rejectsCorruptedJpegBytes() {
        byte[] invalid = new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};

        assertThatThrownBy(() -> stripper.stripMetadata(invalid, "image/jpeg"))
                .isInstanceOf(DomainValidationException.class);
    }

    @Test
    void rejectsPngWithDimensionsExceedingLimitBeforeFullDecode() throws Exception {
        PhotoMetadataStripper strictStripper = new PhotoMetadataStripper(new PhotoStorageProperties(
                "./data/photos", 1024 * 1024, 100, 100, 10_000L, Set.of("image/png")));

        // Minimal PNG with valid IHDR claiming 20000x20000 (1.6 GB uncompressed if decoded)
        ByteArrayOutputStream png = new ByteArrayOutputStream();
        png.write(new byte[] {(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
        byte[] ihdrData = ByteBuffer.allocate(13)
                .putInt(20_000)
                .putInt(20_000)
                .put((byte) 8) // bit depth
                .put((byte) 2) // color type RGB
                .put((byte) 0) // compression
                .put((byte) 0) // filter
                .put((byte) 0) // interlace
                .array();
        png.write(ByteBuffer.allocate(4).putInt(ihdrData.length).array());
        byte[] ihdrType = "IHDR".getBytes(StandardCharsets.US_ASCII);
        png.write(ihdrType);
        png.write(ihdrData);
        CRC32 crc = new CRC32();
        crc.update(ihdrType);
        crc.update(ihdrData);
        png.write(ByteBuffer.allocate(4).putInt((int) crc.getValue()).array());

        assertThatThrownBy(() -> strictStripper.stripMetadata(png.toByteArray(), "image/png"))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("exceed maximum allowed");
    }

    @Test
    void rejectsWebpWithOversizedVp8xDimensions() {
        PhotoMetadataStripper strictStripper = new PhotoMetadataStripper(new PhotoStorageProperties(
                "./data/photos", 1024 * 1024, 1024, 1024, 1_000_000L, Set.of("image/webp")));

        byte[] vp8xPayload = new byte[10];
        // Canvas width - 1 = 2000 (2001 px), height - 1 = 2000 (2001 px)
        int dim = 2000;
        vp8xPayload[4] = (byte) (dim & 0xFF);
        vp8xPayload[5] = (byte) ((dim >> 8) & 0xFF);
        vp8xPayload[6] = (byte) ((dim >> 16) & 0xFF);
        vp8xPayload[7] = (byte) (dim & 0xFF);
        vp8xPayload[8] = (byte) ((dim >> 8) & 0xFF);
        vp8xPayload[9] = (byte) ((dim >> 16) & 0xFF);

        ByteArrayOutputStream body = new ByteArrayOutputStream();
        writeRiffChunk(body, "VP8X", vp8xPayload);
        byte[] bodyBytes = body.toByteArray();
        ByteBuffer webp = ByteBuffer.allocate(12 + bodyBytes.length).order(ByteOrder.LITTLE_ENDIAN);
        webp.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        webp.putInt(4 + bodyBytes.length);
        webp.put("WEBP".getBytes(StandardCharsets.US_ASCII));
        webp.put(bodyBytes);

        assertThatThrownBy(() -> strictStripper.stripMetadata(webp.array(), "image/webp"))
                .isInstanceOf(DomainValidationException.class)
                .hasMessageContaining("exceed maximum allowed");
    }

    private void writeRiffChunk(ByteArrayOutputStream out, String fourCc, byte[] payload) {
        out.writeBytes(fourCc.getBytes(StandardCharsets.US_ASCII));
        out.writeBytes(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(payload.length).array());
        out.writeBytes(payload);
        if ((payload.length & 1) == 1) {
            out.write(0);
        }
    }
}
