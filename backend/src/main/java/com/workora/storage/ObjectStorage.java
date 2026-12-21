package com.workora.storage;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.UUID;

public interface ObjectStorage {

    String allocateKey(UUID tenantId, String category, String fileName);

    void put(UUID tenantId, String objectKey, InputStream body, long contentLength, String contentType);

    InputStream open(UUID tenantId, String objectKey);

    void delete(UUID tenantId, String objectKey);

    boolean exists(UUID tenantId, String objectKey);

    default String put(UUID tenantId, String category, String fileName, byte[] body, String contentType) {
        String key = allocateKey(tenantId, category, fileName);
        put(tenantId, key, new ByteArrayInputStream(body), body.length, contentType);
        return key;
    }

    default byte[] get(UUID tenantId, String objectKey) {
        try (InputStream stream = open(tenantId, objectKey)) {
            return stream.readAllBytes();
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read file", ex);
        }
    }
}
