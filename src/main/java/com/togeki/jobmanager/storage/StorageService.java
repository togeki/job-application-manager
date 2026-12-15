package com.togeki.jobmanager.storage;

import java.io.IOException;
import java.io.InputStream;

public interface StorageService {

    // Store validated file content and return its object key
    String store(byte[] content) throws IOException;

    // Open a stored object for reading
    InputStream open(String objectKey) throws IOException;

    // Remove a stored object if it exists
    void delete(String objectKey) throws IOException;
}
