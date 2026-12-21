package com.workora.storage;

import com.workora.common.config.WorkoraProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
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
    public String put(UUID tenantId, String category, String fileName, byte[] body, String contentType) {
        String key = tenantId + "/" + category + "/" + UUID.randomUUID() + "-" + ObjectKeys.safeFileName(fileName);
        Path target = resolve(tenantId, key);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, body);
            return key;
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to store file", ex);
        }
    }

    @Override
    public byte[] get(UUID tenantId, String objectKey) {
        try {
            return Files.readAllBytes(resolve(tenantId, objectKey));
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

    private Path resolve(UUID tenantId, String objectKey) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root)) {
            throw new IllegalStateException("File path escaped storage root");
        }
        return path;
    }
}
