package com.togeki.jobmanager.attachment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

import java.nio.charset.StandardCharsets;

import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AttachmentUploadValidatorTest {

    private final AttachmentUploadValidator validator =
            new AttachmentUploadValidator();

    @Test
    void acceptsPdfSignature() throws IOException {

        byte[] content = bytes(
                "%PDF-1.7\nSynthetic test content");

        var result = validate(
                "履歴書.PDF", content);

        assertEquals(
                "履歴書.PDF",
                result.originalFilename());

        assertEquals(
                "application/pdf",
                result.contentType());

        assertEquals(
                content.length,
                result.sizeBytes());

        assertArrayEquals(
                content,
                result.content());
    }

    @Test
    void acceptsSupportedImageSignatures()
            throws IOException {

        assertEquals(
                "image/png",
                validate(
                    "sample.png",
                    new byte[] {
                        (byte) 0x89,
                        0x50, 0x4E, 0x47,
                        0x0D, 0x0A, 0x1A, 0x0A
                    })
                    .contentType());

        assertEquals(
                "image/jpeg",
                validate(
                    "sample.jpg",
                    new byte[] {
                        (byte) 0xFF,
                        (byte) 0xD8,
                        (byte) 0xFF
                    })
                    .contentType());

        assertEquals(
                "image/webp",
                validate(
                    "sample.webp",
                    bytes("RIFF0000WEBP"))
                    .contentType());
    }

    @Test
    void acceptsUtf8TextAndCsv()
            throws IOException {

        assertEquals(
                "text/plain",
                validate(
                    "面接メモ.txt",
                    bytes("質問\n回答\tメモ"))
                    .contentType());

        assertEquals(
                "text/csv",
                validate(
                    "企業一覧.csv",
                    bytes("企業名,職種\n株式会社ABC,SE"))
                    .contentType());
    }

    @Test
    void rejectsUnsupportedExtensions() {

        for (String filename : new String[] {
                "program.exe",
                "page.html",
                "vector.svg",
                "document.docm",
                "workbook.xlsm",
                "archive.zip"
        }) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> validate(
                        filename,
                        bytes("test")));
        }
    }

    @Test
    void rejectsUnsafeFilenames() {

        for (String filename : new String[] {
                "../resume.pdf",
                "/tmp/resume.pdf",
                "folder\\resume.pdf",
                "invalid\nname.pdf",
                ".hidden.pdf",
                "",
                null,
                "x".repeat(256) + ".pdf"
        }) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> validate(
                        filename,
                        bytes("%PDF-1.7")));
        }
    }

    @Test
    void rejectsMismatchedFileContent() {

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "fake.pdf",
                    bytes("<html>Not a PDF</html>")));

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "fake.png",
                    bytes("%PDF-1.7")));

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "binary.txt",
                    new byte[] {0, 1, 2}));

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "invalid-utf8.txt",
                    new byte[] {(byte) 0xFF}));
    }

    @Test
    void rejectsEmptyAndOversizedFiles() {

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "empty.txt",
                    new byte[0]));

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "large.pdf",
                    new byte[
                        AttachmentUploadValidator
                            .MAX_FILE_BYTES + 1]));
    }

    @Test
    void acceptsOfficeDocumentStructure()
            throws IOException {

        assertEquals(
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                validate(
                    "document.docx",
                    officePackage(
                        "word/document.xml",
                        "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
                        false))
                    .contentType());

        assertEquals(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                validate(
                    "workbook.xlsx",
                    officePackage(
                        "xl/workbook.xml",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml",
                        false))
                    .contentType());

        assertEquals(
                "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                validate(
                    "slides.pptx",
                    officePackage(
                        "ppt/presentation.xml",
                        "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml",
                        false))
                    .contentType());
    }

    @Test
    void rejectsMismatchedOfficeStructure()
            throws IOException {

        byte[] document = officePackage(
                "word/document.xml",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
                false);

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "fake.xlsx",
                    document));

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "fake.docx",
                    bytes("Not a ZIP archive")));
    }

    @Test
    void rejectsMacroEnabledOfficeContent()
            throws IOException {

        byte[] withMacroEntry = officePackage(
                "word/document.xml",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml",
                true);

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "macro.docx",
                    withMacroEntry));

        byte[] macroEnabledManifest = officePackage(
                "word/document.xml",
                "application/vnd.ms-word.document.macroEnabled.main+xml",
                false);

        assertThrows(
                IllegalArgumentException.class,
                () -> validate(
                    "macro.docx",
                    macroEnabledManifest));
    }

    private AttachmentUploadValidator.ValidatedUpload validate(
            String filename,
            byte[] content)
            throws IOException {

        try (var input =
                new ByteArrayInputStream(content)) {

            return validator.validate(
                    filename, input);
        }
    }

    private byte[] bytes(String value) {

        return value.getBytes(
                StandardCharsets.UTF_8);
    }

    // Create a synthetic Office package for structure tests
    private byte[] officePackage(
            String mainPart,
            String mainType,
            boolean includeMacro)
            throws IOException {

        ByteArrayOutputStream output =
                new ByteArrayOutputStream();

        try (ZipOutputStream zip =
                new ZipOutputStream(output)) {

            String manifest = """
                    <?xml version="1.0" encoding="UTF-8"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                        <Override PartName="/%s" ContentType="%s"/>
                    </Types>
                    """.formatted(
                        mainPart, mainType);

            writeEntry(
                    zip,
                    "[Content_Types].xml",
                    bytes(manifest));

            writeEntry(
                    zip,
                    mainPart,
                    bytes("<document/>"));

            if (includeMacro) {

                writeEntry(
                        zip,
                        "word/vbaProject.bin",
                        new byte[] {1, 2, 3});
            }
        }

        return output.toByteArray();
    }

    private void writeEntry(
            ZipOutputStream zip,
            String name,
            byte[] content)
            throws IOException {

        zip.putNextEntry(
                new ZipEntry(name));

        zip.write(content);

        zip.closeEntry();
    }
}
