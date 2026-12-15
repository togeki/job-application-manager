package com.togeki.jobmanager.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class LocalStorageServiceTest {

    @TempDir
    Path tempDirectory;

    @Test
    void storesReadsAndDeletesFile() throws IOException {

        Path root =
                tempDirectory.resolve("attachments");

        StorageService storage =
                new LocalStorageService(root.toString());

        byte[] content = {1, 2, 3, 4};

        assertFalse(Files.exists(root));

        String key = storage.store(content);

        assertEquals(
                key,
                UUID.fromString(key).toString());

        assertTrue(
                Files.isRegularFile(root.resolve(key)));

        try (var input = storage.open(key)) {

            assertArrayEquals(
                    content,
                    input.readAllBytes());
        }

        storage.delete(key);

        assertFalse(Files.exists(root.resolve(key)));

        assertThrows(
                IOException.class,
                () -> storage.open(key));

        // Deleting an absent object is safe
        storage.delete(key);
    }

    @Test
    void generatesIndependentObjectKeys()
            throws IOException {

        StorageService storage =
                new LocalStorageService(
                    tempDirectory.toString());

        String first =
                storage.store(new byte[] {1});

        String second =
                storage.store(new byte[] {2});

        assertNotEquals(first, second);

        try (var input = storage.open(first)) {

            assertArrayEquals(
                    new byte[] {1},
                    input.readAllBytes());
        }

        try (var input = storage.open(second)) {

            assertArrayEquals(
                    new byte[] {2},
                    input.readAllBytes());
        }
    }

    @Test
    void rejectsInvalidObjectKeys()
            throws IOException {

        StorageService storage =
                new LocalStorageService(
                    tempDirectory
                        .resolve("attachments")
                        .toString());

        Path outside =
                tempDirectory.resolve("outside.txt");

        Files.writeString(outside, "Protected content");

        for (String key : new String[] {
                "../outside.txt",
                "/etc/passwd",
                "履歴書.pdf",
                "..",
                "",
                null
        }) {

            assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.open(key));

            assertThrows(
                    IllegalArgumentException.class,
                    () -> storage.delete(key));
        }

        assertEquals(
                "Protected content",
                Files.readString(outside));
    }

    @Test
    void rejectsSymbolicLinkObjects()
            throws IOException {

        Path root =
                tempDirectory.resolve("attachments");

        Files.createDirectories(root);

        StorageService storage =
                new LocalStorageService(root.toString());

        Path outside =
                tempDirectory.resolve("outside.txt");

        Files.writeString(outside, "Protected content");

        String key =
                UUID.randomUUID().toString();

        Path link = root.resolve(key);

        Files.createSymbolicLink(link, outside);

        assertThrows(
                IOException.class,
                () -> storage.open(key));

        assertThrows(
                IOException.class,
                () -> storage.delete(key));

        assertEquals(
                "Protected content",
                Files.readString(outside));

        assertTrue(Files.isSymbolicLink(link));
    }

    @Test
    void rejectsSymbolicLinkStorageRoot()
            throws IOException {

        Path outside =
                tempDirectory.resolve("outside");

        Files.createDirectories(outside);

        Path link =
                tempDirectory.resolve("attachments");

        Files.createSymbolicLink(link, outside);

        StorageService storage =
                new LocalStorageService(link.toString());

        assertThrows(
                IOException.class,
                () -> storage.store(new byte[] {1}));

        try (var files = Files.list(outside)) {

            assertEquals(0L, files.count());
        }
    }

    @Test
    void rejectsEmptyFileContent() {

        StorageService storage =
                new LocalStorageService(
                    tempDirectory.toString());

        assertThrows(
                IllegalArgumentException.class,
                () -> storage.store(new byte[0]));

        assertThrows(
                IllegalArgumentException.class,
                () -> storage.store(null));
    }
}
