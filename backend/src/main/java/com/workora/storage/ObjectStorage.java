package com.workora.storage;

import java.util.UUID;

public interface ObjectStorage {

    String put(UUID tenantId, String category, String fileName, byte[] body, String contentType);

    byte[] get(UUID tenantId, String objectKey);

    void delete(UUID tenantId, String objectKey);
}
