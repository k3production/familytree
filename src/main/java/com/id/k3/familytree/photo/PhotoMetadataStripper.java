package com.id.k3.familytree.photo;

import com.id.k3.familytree.common.DomainValidationException;
import com.id.k3.familytree.config.PhotoStorageProperties;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Strips EXIF, XMP, GPS, and other embedded metadata from uploaded images before storage.
 */
@RequiredArgsConstructor
@Component
public class PhotoMetadataStripper {

    private static final int VP8X_EXIF_FLAG = 0x08;
    private static final int VP8X_XMP_FLAG = 0x04;

    private final PhotoStorageProperties properties;

    public byte[] stripMetadata(byte[] content, String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> reencode(content, "jpg", false);
            case "image/png" -> reencode(content, "png", true);
            case "image/webp" -> stripWebpMetadata(content);
            default -> throw new DomainValidationException("Unsupported image format for metadata stripping");
        };
    }

    private byte[] reencode(byte[] content, String formatName, boolean preserveAlpha) {
        try (ImageInputStream imageInput = ImageIO.createImageInputStream(new ByteArrayInputStream(content))) {
            if (imageInput == null) {
                throw new DomainValidationException("Corrupted or unreadable image file");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new DomainValidationException("Corrupted or unreadable image file");
            }
            ImageReader reader = readers.next();
            BufferedImage source;
            try {
                reader.setInput(imageInput, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                validateDimensions(width, height);
                source = reader.read(0);
            } finally {
                reader.dispose();
            }
            if (source == null) {
                throw new DomainValidationException("Corrupted or unreadable image file");
            }
            boolean hasAlpha = preserveAlpha && source.getColorModel().hasAlpha();
            int imageType = hasAlpha ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB;
            BufferedImage clean = new BufferedImage(source.getWidth(), source.getHeight(), imageType);
            Graphics2D graphics = clean.createGraphics();
            try {
                if (!hasAlpha) {
                    graphics.setColor(Color.WHITE);
                    graphics.fillRect(0, 0, source.getWidth(), source.getHeight());
                }
                graphics.drawImage(source, 0, 0, null);
            } finally {
                graphics.dispose();
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!ImageIO.write(clean, formatName, out)) {
                throw new PhotoStorageException("No image writer available for format: " + formatName, null);
            }
            return out.toByteArray();
        } catch (IOException | IndexOutOfBoundsException | IllegalArgumentException | NegativeArraySizeException ex) {
            throw new DomainValidationException("Failed to decode uploaded image");
        }
    }

    private byte[] stripWebpMetadata(byte[] content) {
        if (content.length < 12) {
            throw new DomainValidationException("Corrupted or unreadable WebP image");
        }
        ByteArrayOutputStream chunksOut = new ByteArrayOutputStream();
        long offset = 12L;
        while (offset < content.length) {
            if (offset + 8L > content.length) {
                throw new DomainValidationException("Corrupted or truncated WebP chunk header");
            }
            int chunkOffset = (int) offset;
            String fourCc = new String(content, chunkOffset, 4, StandardCharsets.US_ASCII);
            long chunkSize = Integer.toUnsignedLong(readLittleEndianInt(content, chunkOffset + 4));
            long dataStart = offset + 8L;
            long paddedSize = chunkSize + (chunkSize & 1L);
            if (dataStart + chunkSize > content.length) {
                throw new DomainValidationException("Truncated WebP chunk payload");
            }

            int dataStartInt = (int) dataStart;
            int chunkSizeInt = (int) chunkSize;
            validateWebpChunkDimensions(fourCc, content, dataStartInt, chunkSizeInt);

            if (!"EXIF".equals(fourCc) && !"XMP ".equals(fourCc)) {
                chunksOut.write(content, chunkOffset, 8);
                if ("VP8X".equals(fourCc) && chunkSizeInt >= 1) {
                    byte[] payload = new byte[chunkSizeInt];
                    System.arraycopy(content, dataStartInt, payload, 0, chunkSizeInt);
                    payload[0] = (byte) (payload[0] & ~(VP8X_EXIF_FLAG | VP8X_XMP_FLAG));
                    chunksOut.write(payload, 0, chunkSizeInt);
                } else {
                    chunksOut.write(content, dataStartInt, chunkSizeInt);
                }
                if ((chunkSizeInt & 1) == 1) {
                    chunksOut.write(0);
                }
            }

            offset = dataStart + paddedSize;
        }

        byte[] body = chunksOut.toByteArray();
        int riffSize = 4 + body.length;
        ByteBuffer result = ByteBuffer.allocate(12 + body.length).order(ByteOrder.LITTLE_ENDIAN);
        result.put("RIFF".getBytes(StandardCharsets.US_ASCII));
        result.putInt(riffSize);
        result.put("WEBP".getBytes(StandardCharsets.US_ASCII));
        result.put(body);
        return result.array();
    }

    private void validateWebpChunkDimensions(String fourCc, byte[] content, int dataStart, int chunkSize) {
        if ("VP8X".equals(fourCc) && chunkSize >= 10) {
            int width = 1 + readLittleEndianUnsigned24(content, dataStart + 4);
            int height = 1 + readLittleEndianUnsigned24(content, dataStart + 7);
            validateDimensions(width, height);
        } else if ("VP8 ".equals(fourCc)
                && chunkSize >= 10
                && (content[dataStart + 3] & 0xFF) == 0x9D
                && (content[dataStart + 4] & 0xFF) == 0x01
                && (content[dataStart + 5] & 0xFF) == 0x2A) {
            int width = readLittleEndianUnsigned16(content, dataStart + 6) & 0x3FFF;
            int height = readLittleEndianUnsigned16(content, dataStart + 8) & 0x3FFF;
            validateDimensions(width, height);
        } else if ("VP8L".equals(fourCc) && chunkSize >= 5 && (content[dataStart] & 0xFF) == 0x2F) {
            int bits = readLittleEndianInt(content, dataStart + 1);
            int width = (bits & 0x3FFF) + 1;
            int height = ((bits >>> 14) & 0x3FFF) + 1;
            validateDimensions(width, height);
        }
    }

    private void validateDimensions(int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new DomainValidationException("Invalid image dimensions: " + width + "x" + height);
        }
        if (width > properties.maxWidth() || height > properties.maxHeight()) {
            throw new DomainValidationException(
                    "Image dimensions " + width + "x" + height + " exceed maximum allowed "
                            + properties.maxWidth() + "x" + properties.maxHeight());
        }
        long pixels = (long) width * (long) height;
        if (pixels > properties.maxPixels()) {
            throw new DomainValidationException(
                    "Image pixel count " + pixels + " exceeds maximum allowed " + properties.maxPixels());
        }
    }

    private int readLittleEndianUnsigned16(byte[] data, int offset) {
        return (data[offset] & 0xFF) | ((data[offset + 1] & 0xFF) << 8);
    }

    private int readLittleEndianUnsigned24(byte[] data, int offset) {
        return (data[offset] & 0xFF)
                | ((data[offset + 1] & 0xFF) << 8)
                | ((data[offset + 2] & 0xFF) << 16);
    }

    private int readLittleEndianInt(byte[] data, int offset) {
        return (data[offset] & 0xFF)
                | ((data[offset + 1] & 0xFF) << 8)
                | ((data[offset + 2] & 0xFF) << 16)
                | ((data[offset + 3] & 0xFF) << 24);
    }
}
