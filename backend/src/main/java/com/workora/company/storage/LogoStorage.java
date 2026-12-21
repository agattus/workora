package com.workora.company.storage;

import java.util.UUID;

public interface LogoStorage {

    String store(UUID tenantId, String extension, byte[] bytes, String contentType);

    byte[] read(String objectKey);

    void delete(String objectKey);

    void deleteTenantLogos(UUID tenantId);
}
