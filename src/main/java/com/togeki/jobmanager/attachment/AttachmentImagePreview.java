package com.togeki.jobmanager.attachment;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.MemoryCacheImageInputStream;

public final class AttachmentImagePreview {

    private static final int MAX_EDGE = 1600;

    private static final long MAX_PIXELS = 24_000_000L;

    private AttachmentImagePreview() {
    }

    // Allow only image formats supported by the standard JDK
    public static boolean supports(String contentType) {

        return "image/png".equals(contentType)
                || "image/jpeg".equals(contentType);
    }

    // Decode and re-encode a bounded image without copying metadata
    public static byte[] render(
            AttachmentService.Download download) {

        if (!supports(download.contentType())) {

            throw new IllegalArgumentException(
                    "このファイルはプレビューできません。");
        }

        try (var input =
                new MemoryCacheImageInputStream(
                    new ByteArrayInputStream(
                        download.content()))) {

            var readers =
                    ImageIO.getImageReaders(input);

            if (!readers.hasNext()) {

                throw invalidImage();
            }

            ImageReader reader = readers.next();

            try {

                String format = reader.getFormatName();

                boolean matchingFormat =
                        "image/png".equals(download.contentType())
                            && "png".equalsIgnoreCase(format)
                        || "image/jpeg".equals(download.contentType())
                            && "jpeg".equalsIgnoreCase(format);

                if (!matchingFormat) {

                    throw invalidImage();
                }

                reader.setInput(
                        input, true, true);

                int width = reader.getWidth(0);
                int height = reader.getHeight(0);

                // Check dimensions before decoding pixel data
                if (width <= 0
                        || height <= 0
                        || (long) width * height > MAX_PIXELS) {

                    throw new IllegalArgumentException(
                            "画像が大きすぎるためプレビューできません。");
                }

                int factor = (int) Math.max(
                        1L,
                        ((long) Math.max(width, height)
                            + MAX_EDGE - 1) / MAX_EDGE);

                var params =
                        reader.getDefaultReadParam();

                params.setSourceSubsampling(
                        factor, factor, 0, 0);

                BufferedImage decoded =
                        reader.read(0, params);

                if (decoded == null
                        || decoded.getWidth() > MAX_EDGE
                        || decoded.getHeight() > MAX_EDGE) {

                    throw invalidImage();
                }

                // Create a fresh image without source metadata
                BufferedImage preview =
                        new BufferedImage(
                            decoded.getWidth(),
                            decoded.getHeight(),
                            BufferedImage.TYPE_INT_ARGB);

                Graphics2D graphics =
                        preview.createGraphics();

                try {

                    graphics.drawImage(
                            decoded, 0, 0, null);

                } finally {

                    graphics.dispose();

                    decoded.flush();
                }

                try {

                    ByteArrayOutputStream output =
                            new ByteArrayOutputStream();

                    if (!ImageIO.write(
                            preview, "png", output)) {

                        throw invalidImage();
                    }

                    return output.toByteArray();

                } finally {

                    preview.flush();
                }

            } finally {

                reader.dispose();
            }

        } catch (IOException ex) {

            throw new IllegalArgumentException(
                    "画像を読み込めませんでした。",
                    ex);
        }
    }

    private static IllegalArgumentException invalidImage() {

        return new IllegalArgumentException(
                "画像をプレビューできませんでした。");
    }
}
