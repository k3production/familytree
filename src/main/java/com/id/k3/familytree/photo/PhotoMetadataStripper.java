package com.id.k3.familytree.photo;

import com.id.k3.familytree.common.DomainValidationException;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import javax.imageio.ImageIO;
import org.springframework.stereotype.Component;

/**
 * Strips EXIF, XMP, GPS, and other embedded metadata from uploaded images before storage.
 */
@Component
public class PhotoMetadataStripper {

    private static final int VP8X_EXIF_FLAG = 0x08;
    private static final int VP8X_XMP_FLAG = 0x04;

    public byte[] stripMetadata(byte[] content, String contentType) {
        return switch (contentType) {
            case "image/jpeg" -> reencode(content, "jpg", false);
            case "image/png" -> reencode(content, "png", true);
            case "image/webp" -> stripWebpMetadata(content);
            default -> throw new DomainValidationException("Unsupported image format for metadata stripping");
        };
    }

    private byte[] reencode(byte[] content, String formatName, boolean preserveAlpha) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(content));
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
        } catch (IOException ex) {
            throw new DomainValidationException("Failed to decode uploaded image");
        }
    }

    private byte[] stripWebpMetadata(byte[] content) {
        if (content.length < 12) {
            throw new DomainValidationException("Corrupted or unreadable WebP image");
        }
        ByteArrayOutputStream chunksOut = new ByteArrayOutputStream();
        int offset = 12;
        while (offset < content.length) {
            if (offset + 8 > content.length) {
                throw new DomainValidationException("Corrupted or truncated WebP chunk header");
            }
            String fourCc = new String(content, offset, 4, StandardCharsets.US_ASCII);
            int chunkSize = readLittleEndianInt(content, offset + 4);
            if (chunkSize < 0) {
                throw new DomainValidationException("Invalid WebP chunk size");
            }
            int dataStart = offset + 8;
            int paddedSize = chunkSize + (chunkSize & 1);
            if (dataStart + chunkSize > content.length) {
                throw new DomainValidationException("Truncated WebP chunk payload");
            }

            if (!"EXIF".equals(fourCc) && !"XMP ".equals(fourCc)) {
                chunksOut.write(content, offset, 8);
                if ("VP8X".equals(fourCc) && chunkSize >= 1) {
                    byte[] payload = new byte[chunkSize];
                    System.arraycopy(content, dataStart, payload, 0, chunkSize);
                    payload[0] = (byte) (payload[0] & ~(VP8X_EXIF_FLAG | VP8X_XMP_FLAG));
                    chunksOut.write(payload, 0, chunkSize);
                } else {
                    chunksOut.write(content, dataStart, chunkSize);
                }
                if ((chunkSize & 1) == 1) {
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

    private int readLittleEndianInt(byte[] data, int offset) {
        return (data[offset] & 0xFF)
                | ((data[offset + 1] & 0xFF) << 8)
                | ((data[offset + 2] & 0xFF) << 16)
                | ((data[offset + 3] & 0xFF) << 24);
    }
}
