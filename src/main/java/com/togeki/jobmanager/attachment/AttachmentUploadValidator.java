package com.togeki.jobmanager.attachment;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;

import org.springframework.stereotype.Component;

@Component
public class AttachmentUploadValidator {

    public static final int MAX_FILE_BYTES =
            10 * 1024 * 1024;

    public static final long MAX_USER_BYTES =
            500L * 1024 * 1024;

    private static final int MAX_ZIP_ENTRIES = 4096;

    private static final long MAX_EXPANDED_BYTES =
            64L * 1024 * 1024;

    private static final int MAX_MANIFEST_BYTES =
            256 * 1024;

    private static final Map<String, String> ALLOWED_TYPES =
            Map.ofEntries(
                Map.entry("pdf", "application/pdf"),
                Map.entry("png", "image/png"),
                Map.entry("jpg", "image/jpeg"),
                Map.entry("jpeg", "image/jpeg"),
                Map.entry("webp", "image/webp"),
                Map.entry("txt", "text/plain"),
                Map.entry("csv", "text/csv"),

                Map.entry(
                    "docx",
                    "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),

                Map.entry(
                    "xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),

                Map.entry(
                    "pptx",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation"));

    // Validated data for the attachment service
    public record ValidatedUpload(
            String originalFilename,
            String contentType,
            byte[] content) {

        public long sizeBytes() {

            return content.length;
        }
    }

    // Validate the name, size and actual file content
    public ValidatedUpload validate(
            String originalFilename,
            InputStream input)
            throws IOException {

        String filename =
                validateFilename(originalFilename);

        String extension = filename.substring(
                filename.lastIndexOf('.') + 1)
                .toLowerCase(Locale.ROOT);

        String contentType =
                ALLOWED_TYPES.get(extension);

        if (contentType == null) {

            throw new IllegalArgumentException(
                    "このファイル形式はアップロードできません。");
        }

        if (input == null) {

            throw new IllegalArgumentException(
                    "ファイルを選択してください。");
        }

        // Never read an unlimited amount of uploaded data
        byte[] content =
                input.readNBytes(MAX_FILE_BYTES + 1);

        if (content.length == 0) {

            throw new IllegalArgumentException(
                    "空のファイルはアップロードできません。");
        }

        if (content.length > MAX_FILE_BYTES) {

            throw new IllegalArgumentException(
                    "ファイルサイズは10MB以内にしてください。");
        }

        boolean valid = switch (extension) {

            case "pdf" ->
                    matchesAscii(content, 0, "%PDF-");

            case "png" ->
                    matches(
                        content,
                        0,
                        new byte[] {
                            (byte) 0x89,
                            0x50, 0x4E, 0x47,
                            0x0D, 0x0A, 0x1A, 0x0A
                        });

            case "jpg", "jpeg" ->
                    matches(
                        content,
                        0,
                        new byte[] {
                            (byte) 0xFF,
                            (byte) 0xD8,
                            (byte) 0xFF
                        });

            case "webp" ->
                    matchesAscii(content, 0, "RIFF")
                    && matchesAscii(content, 8, "WEBP");

            case "txt", "csv" ->
                    isUtf8Text(content);

            case "docx", "xlsx", "pptx" ->
                    isOfficeDocument(
                        content, extension);

            default -> false;
        };

        if (!valid) {

            throw new IllegalArgumentException(
                    "ファイルの形式または内容が正しくありません。");
        }

        return new ValidatedUpload(
                filename,
                contentType,
                content);
    }

    // Reject paths, control characters and ambiguous names
    private String validateFilename(String value) {

        if (value == null) {

            throw invalidFilename();
        }

        String filename = value.strip();

        if (filename.isEmpty()
                || filename.length() > 255
                || filename.contains("/")
                || filename.contains("\\")
                || filename.startsWith(".")
                || filename.lastIndexOf('.') <= 0
                || filename.endsWith(".")
                || filename.codePoints().anyMatch(
                    cp -> Character.isISOControl(cp)
                        || Character.getType(cp)
                            == Character.FORMAT)) {

            throw invalidFilename();
        }

        return filename;
    }

    private IllegalArgumentException invalidFilename() {

        return new IllegalArgumentException(
                "ファイル名を確認してください。");
    }

    // Compare a signature at a fixed byte offset
    private boolean matches(
            byte[] content,
            int offset,
            byte[] signature) {

        if (content.length < offset + signature.length) {

            return false;
        }

        for (int i = 0; i < signature.length; i++) {

            if (content[offset + i] != signature[i]) {

                return false;
            }
        }

        return true;
    }

    private boolean matchesAscii(
            byte[] content,
            int offset,
            String signature) {

        return matches(
                content,
                offset,
                signature.getBytes(
                    StandardCharsets.US_ASCII));
    }

    // Accept UTF-8 text with ordinary whitespace
    private boolean isUtf8Text(byte[] content) {

        try {

            String text = StandardCharsets.UTF_8
                    .newDecoder()
                    .decode(ByteBuffer.wrap(content))
                    .toString();

            return text.codePoints()
                    .noneMatch(cp ->
                        Character.isISOControl(cp)
                        && cp != '\n'
                        && cp != '\r'
                        && cp != '\t');

        } catch (CharacterCodingException ex) {

            return false;
        }
    }

    // Inspect Office ZIP packages without extracting files
    private boolean isOfficeDocument(
            byte[] content,
            String extension) {

        if (!matches(
                content,
                0,
                new byte[] {0x50, 0x4B, 0x03, 0x04})) {

            return false;
        }

        String mainPart = switch (extension) {

            case "docx" -> "word/document.xml";
            case "xlsx" -> "xl/workbook.xml";
            case "pptx" -> "ppt/presentation.xml";
            default -> throw new IllegalArgumentException(
                    "Unsupported Office format.");
        };

        String mainContentType = switch (extension) {

            case "docx" ->
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml";

            case "xlsx" ->
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml";

            case "pptx" ->
                "application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml";

            default -> throw new IllegalArgumentException(
                    "Unsupported Office format.");
        };

        Set<String> entries = new HashSet<>();

        long expandedBytes = 0;

        byte[] manifest = null;

        byte[] buffer = new byte[8192];

        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(content))) {

            ZipEntry entry;

            while ((entry = zip.getNextEntry()) != null) {

                String name = entry.getName();

                String lowerName =
                        name.toLowerCase(Locale.ROOT);

                // Limit archive complexity and reject unsafe entries
                if (!entries.add(name)
                        || entries.size() > MAX_ZIP_ENTRIES
                        || name.startsWith("/")
                        || name.contains("\\")
                        || name.contains(":")
                        || Set.of(name.split("/", -1))
                            .contains("..")
                        || lowerName.contains("vbaproject")
                        || lowerName.contains("vbadata")
                        || lowerName.contains("macrosheet")) {

                    return false;
                }

                ByteArrayOutputStream manifestOutput =
                        "[Content_Types].xml".equals(name)
                        ? new ByteArrayOutputStream()
                        : null;

                int read;

                while ((read = zip.read(buffer)) != -1) {

                    expandedBytes += read;

                    if (expandedBytes > MAX_EXPANDED_BYTES) {

                        return false;
                    }

                    if (manifestOutput != null) {

                        if (manifestOutput.size() + read
                                > MAX_MANIFEST_BYTES) {

                            return false;
                        }

                        manifestOutput.write(
                                buffer, 0, read);
                    }
                }

                if (manifestOutput != null) {

                    manifest =
                            manifestOutput.toByteArray();
                }

                zip.closeEntry();
            }

        } catch (IOException
                | IllegalArgumentException ex) {

            return false;
        }

        return entries.contains(mainPart)
                && manifest != null
                && validOfficeManifest(
                    manifest,
                    "/" + mainPart,
                    mainContentType);
    }

    // Validate the declared Office document type
    private boolean validOfficeManifest(
            byte[] manifest,
            String mainPart,
            String expectedType) {

        XMLInputFactory factory =
                XMLInputFactory.newFactory();

        // Prevent external entity and DTD processing
        factory.setProperty(
                XMLInputFactory.SUPPORT_DTD,
                false);

        factory.setProperty(
                XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES,
                false);

        boolean mainTypeFound = false;

        try {

            var reader = factory.createXMLStreamReader(
                    new ByteArrayInputStream(manifest));

            try {

                while (reader.hasNext()) {

                    int event = reader.next();

                    if (event == XMLStreamConstants.DTD
                            || event == XMLStreamConstants.ENTITY_REFERENCE) {

                        return false;
                    }

                    if (event != XMLStreamConstants.START_ELEMENT) {

                        continue;
                    }

                    String type = reader.getAttributeValue(
                            null, "ContentType");

                    if (type == null) {

                        continue;
                    }

                    String lowerType =
                            type.toLowerCase(Locale.ROOT);

                    // Reject macro-enabled document declarations
                    if (lowerType.contains("macroenabled")
                            || lowerType.contains("vbaproject")
                            || lowerType.contains("vbadata")
                            || lowerType.contains("macrosheet")) {

                        return false;
                    }

                    String part = reader.getAttributeValue(
                            null, "PartName");

                    if ("Override".equals(
                            reader.getLocalName())
                            && mainPart.equals(part)
                            && expectedType.equals(type)) {

                        mainTypeFound = true;
                    }
                }

            } finally {

                reader.close();
            }

        } catch (XMLStreamException ex) {

            return false;
        }

        return mainTypeFound;
    }
}
