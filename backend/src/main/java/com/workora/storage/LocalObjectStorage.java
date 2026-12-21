package com.workora.storage;

import com.workora.common.config.WorkoraProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "workora.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalObjectStorage implements ObjectStorage {

    private final Path root;

    public LocalObjectStorage(WorkoraProperties properties) {
        this.root = Path.of(properties.getStorage().getLocalDir(), "objects").toAbsolutePath().normalize();
    }

    @Override
    public String allocateKey(UUID tenantId, String category, String fileName) {
        return ObjectKeys.allocate(tenantId, category, fileName);
    }

    @Override
    public void put(UUID tenantId, String objectKey, InputStream body, long contentLength, String contentType) {
        Path target = resolve(tenantId, objectKey);
        try {
            Files.createDirectories(target.getParent());
            try (OutputStream output = Files.newOutputStream(target)) {
                body.transferTo(output);
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to store file", ex);
        }
    }

    @Override
    public InputStream open(UUID tenantId, String objectKey) {
        try {
            return Files.newInputStream(resolve(tenantId, objectKey));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read file", ex);
        }
    }

    @Override
    public void delete(UUID tenantId, String objectKey) {
        try {
            Files.deleteIfExists(resolve(tenantId, objectKey));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to delete file", ex);
        }
    }

    @Override
    public boolean exists(UUID tenantId, String objectKey) {
        return Files.exists(resolve(tenantId, objectKey));
    }

    private Path resolve(UUID tenantId, String objectKey) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalStateException("File path escaped storage root");
        }
        return path;
    }
}
