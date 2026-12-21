package com.workora.storage;

import com.workora.common.exception.ApiException;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ObjectStorageTest {

    @Test
    void productionRejectsLocalDisk() {
        assertThrows(IllegalStateException.class, () -> ProductionStorageRules.requireObjectStorage("local"));
        ProductionStorageRules.requireObjectStorage("s3");
    }

    @Test
    void objectKeysStayInsideTheTenantPrefix() {
        UUID tenantId = UUID.randomUUID();
        assertEquals(tenantId + "/projects/file.pdf", ObjectKeys.requireTenant(tenantId, tenantId + "/projects/file.pdf"));
        assertThrows(ApiException.class, () -> ObjectKeys.requireTenant(tenantId, UUID.randomUUID() + "/projects/file.pdf"));
        assertThrows(ApiException.class, () -> ObjectKeys.requireTenant(tenantId, tenantId + "/../secret"));
        assertEquals("photo.png", ObjectKeys.safeFileName("../photo.png"));
        assertTrue(ObjectKeys.allocate(tenantId, "documents", "Award 1.pdf").startsWith(tenantId + "/documents/"));
        assertTrue(ObjectKeys.allocate(tenantId, "documents", "Award 1.pdf").endsWith("-Award_1.pdf"));
    }
}
