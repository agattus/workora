package com.workora.storage;

public final class ProductionStorageRules {

    private ProductionStorageRules() {
    }

    public static void requireObjectStorage(String provider) {
        if (!"s3".equalsIgnoreCase(provider)) {
            throw new IllegalStateException(
                    "Production file storage must use S3-compatible object storage. Local disk is not allowed.");
        }
    }
}
