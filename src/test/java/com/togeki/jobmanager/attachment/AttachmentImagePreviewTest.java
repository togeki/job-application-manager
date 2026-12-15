package com.togeki.jobmanager.attachment;

import java.awt.image.BufferedImage;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AttachmentImagePreviewTest {

    @Test
    void createsPngPreview() throws IOException {

        byte[] original =
                createImage(
                    120,
                    80,
                    "png");

        var download =
                new AttachmentService.Download(
                    "sample.png",
                    "image/png",
                    original);

        byte[] preview =
                AttachmentImagePreview.render(download);

        BufferedImage decoded =
                ImageIO.read(
                    new ByteArrayInputStream(preview));

        assertNotNull(decoded);

        assertEquals(120, decoded.getWidth());

        assertEquals(80, decoded.getHeight());
    }


    @Test
    void createsBoundedPreviewFromJpeg()
            throws IOException {

        byte[] original =
                createImage(
                    2400,
                    1200,
                    "jpeg");

        var download =
                new AttachmentService.Download(
                    "sample.jpg",
                    "image/jpeg",
                    original);

        byte[] preview =
                AttachmentImagePreview.render(download);

        BufferedImage decoded =
                ImageIO.read(
                    new ByteArrayInputStream(preview));

        assertNotNull(decoded);

        assertTrue(decoded.getWidth() <= 1600);

        assertTrue(decoded.getHeight() <= 1600);

        assertEquals(
                decoded.getWidth(),
                decoded.getHeight() * 2);

        // Every preview is encoded as PNG
        assertEquals(
                (byte) 0x89,
                preview[0]);

        assertEquals(
                (byte) 0x50,
                preview[1]);
    }


    @Test
    void rejectsUnsupportedPreviewTypes() {

        for (String type : new String[] {
                "application/pdf",
                "text/plain",
                "image/webp",
                "image/svg+xml"
        }) {

            assertFalse(
                    AttachmentImagePreview.supports(type));

            assertThrows(
                    IllegalArgumentException.class,
                    () -> AttachmentImagePreview.render(
                        new AttachmentService.Download(
                            "sample",
                            type,
                            new byte[] {1, 2, 3})));
        }
    }


    @Test
    void rejectsInvalidOrMismatchedImages()
            throws IOException {

        assertThrows(
                IllegalArgumentException.class,
                () -> AttachmentImagePreview.render(
                    new AttachmentService.Download(
                        "broken.png",
                        "image/png",
                        new byte[] {1, 2, 3})));

        byte[] jpeg =
                createImage(40, 30, "jpeg");

        assertThrows(
                IllegalArgumentException.class,
                () -> AttachmentImagePreview.render(
                    new AttachmentService.Download(
                        "mismatched.png",
                        "image/png",
                        jpeg)));
    }


    private byte[] createImage(
            int width,
            int height,
            String format)
            throws IOException {

        BufferedImage image =
                new BufferedImage(
                    width,
                    height,
                    BufferedImage.TYPE_INT_RGB);

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        try {

            assertTrue(
                    ImageIO.write(
                        image, format, output));

            return output.toByteArray();

        } finally {

            image.flush();
        }
    }
}
