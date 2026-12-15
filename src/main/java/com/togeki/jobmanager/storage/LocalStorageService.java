package com.togeki.jobmanager.storage;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.UUID;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class LocalStorageService implements StorageService {

    private static final Pattern OBJECT_KEY_PATTERN =
            Pattern.compile(
                "[0-9a-f]{8}-[0-9a-f]{4}-"
                + "[0-9a-f]{4}-[0-9a-f]{4}-"
                + "[0-9a-f]{12}");

    private final Path root;

    public LocalStorageService(
            @Value("${jobmanager.storage.root}")
            String storageRoot) {

        this.root = Path.of(storageRoot)
                .toAbsolutePath()
                .normalize();
    }

    // 1. Store a file under a server-generated UUID
    @Override
    public String store(byte[] content)
            throws IOException {

        if (content == null || content.length == 0) {

            throw new IllegalArgumentException(
                    "File content is empty.");
        }

        initializeRoot();

        String objectKey =
                UUID.randomUUID().toString();

        Path target = resolveObject(objectKey);

        // CREATE_NEW prevents overwriting an existing object
        var output = Files.newOutputStream(
                target,
                StandardOpenOption.CREATE_NEW,
                StandardOpenOption.WRITE,
                LinkOption.NOFOLLOW_LINKS);

        try (output) {

            output.write(content);

        } catch (IOException ex) {

            // Remove partially written files
            try {

                Files.deleteIfExists(target);

            } catch (IOException cleanupException) {

                ex.addSuppressed(cleanupException);
            }

            throw ex;
        }

        return objectKey;
    }

    // 2. Open an existing file without following symbolic links
    @Override
    public InputStream open(String objectKey)
            throws IOException {

        Path target = resolveObject(objectKey);

        verifyRoot();

        if (!Files.isRegularFile(
                target,
                LinkOption.NOFOLLOW_LINKS)) {

            throw new IOException(
                    "Stored object is unavailable.");
        }

        return Files.newInputStream(
                target,
                StandardOpenOption.READ,
                LinkOption.NOFOLLOW_LINKS);
    }

    // 3. Delete an object without accessing external paths
    @Override
    public void delete(String objectKey)
            throws IOException {

        Path target = resolveObject(objectKey);

        if (Files.notExists(
                root,
                LinkOption.NOFOLLOW_LINKS)) {

            return;
        }

        verifyRoot();

        if (Files.exists(
                target,
                LinkOption.NOFOLLOW_LINKS)
                && !Files.isRegularFile(
                    target,
                    LinkOption.NOFOLLOW_LINKS)) {

            throw new IOException(
                    "Invalid stored object.");
        }

        Files.deleteIfExists(target);
    }

    // Initialize a private storage directory only when needed
    private void initializeRoot()
            throws IOException {

        if (root.getFileSystem()
                .supportedFileAttributeViews()
                .contains("posix")) {

            Files.createDirectories(
                    root,
                    PosixFilePermissions.asFileAttribute(
                        PosixFilePermissions.fromString(
                            "rwx------")));

        } else {

            Files.createDirectories(root);
        }

        verifyRoot();
    }

    // Reject a symbolic link used as the storage root
    private void verifyRoot()
            throws IOException {

        if (!Files.isDirectory(
                root,
                LinkOption.NOFOLLOW_LINKS)) {

            throw new IOException(
                    "Storage directory is unavailable.");
        }
    }

    // Accept only server-generated object identifiers
    private Path resolveObject(String objectKey) {

        if (objectKey == null
                || !OBJECT_KEY_PATTERN
                    .matcher(objectKey)
                    .matches()) {

            throw new IllegalArgumentException(
                    "Invalid object key.");
        }

        Path target = root.resolve(objectKey)
                .normalize();

        if (!root.equals(target.getParent())) {

            throw new IllegalArgumentException(
                    "Invalid object path.");
        }

        return target;
    }
}
