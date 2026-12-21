package com.workora.storage;

import com.workora.common.exception.ApiException;

import java.util.UUID;

public final class ObjectKeys {

    private ObjectKeys() {
    }

    public static String allocate(UUID tenantId, String category, String fileName) {
        String safeCategory = category == null ? "documents" : category.replaceAll("[^A-Za-z0-9_-]", "");
        if (safeCategory.isBlank()) {
            safeCategory = "documents";
        }
        String key = tenantId + "/" + safeCategory + "/" + UUID.randomUUID() + "-" + safeFileName(fileName);
        return requireTenant(tenantId, key);
    }

    public static String requireTenant(UUID tenantId, String objectKey) {
        String prefix = tenantId + "/";
        if (objectKey == null || !objectKey.startsWith(prefix) || objectKey.contains("..")) {
            throw ApiException.notFound("File not found");
        }
        return objectKey;
    }

    public static String safeFileName(String fileName) {
        String base = fileName == null ? "" : fileName;
        int slash = Math.max(base.lastIndexOf('/'), base.lastIndexOf('\\'));
        if (slash >= 0) {
            base = base.substring(slash + 1);
        }
        String cleaned = base.replaceAll("[^A-Za-z0-9._-]", "_");
        if (cleaned.isBlank() || cleaned.equals(".") || cleaned.equals("..")) {
            return "file";
        }
        return cleaned.length() > 120 ? cleaned.substring(cleaned.length() - 120) : cleaned;
    }
}
