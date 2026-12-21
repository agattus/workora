package com.workora.company.storage;

import com.workora.common.config.WorkoraProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "workora.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalLogoStorage implements LogoStorage {

    private static final List<String> EXTENSIONS = List.of("png", "jpg", "jpeg", "webp");

    private final Path root;

    public LocalLogoStorage(WorkoraProperties properties) {
        this.root = Path.of(properties.getStorage().getLocalDir()).toAbsolutePath().normalize();
    }

    @Override
    public String store(UUID tenantId, String extension, byte[] bytes, String contentType) {
        Path target = tenantDir(tenantId).resolve("logo." + extension);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
            return tenantId + "/logo." + extension;
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to store company logo", ex);
        }
    }

    @Override
    public byte[] read(String objectKey) {
        Path path = resolve(objectKey);
        try {
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to read company logo", ex);
        }
    }

    @Override
    public void delete(String objectKey) {
        try {
            Files.deleteIfExists(resolve(objectKey));
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to delete company logo", ex);
        }
    }

    @Override
    public void deleteTenantLogos(UUID tenantId) {
        Path dir = tenantDir(tenantId);
        for (String extension : EXTENSIONS) {
            try {
                Files.deleteIfExists(dir.resolve("logo." + extension));
            } catch (IOException ex) {
                throw new IllegalStateException("Unable to delete company logo", ex);
            }
        }
    }

    public boolean exists(String objectKey) {
        return Files.exists(resolve(objectKey));
    }

    private Path tenantDir(UUID tenantId) {
        return root.resolve(tenantId.toString());
    }

    private Path resolve(String objectKey) {
        Path candidate = Path.of(objectKey);
        if (candidate.isAbsolute()) {
            return candidate.normalize();
        }
        Path resolved = root.resolve(objectKey).normalize();
        if (!resolved.startsWith(root)) {
            throw new IllegalStateException("Invalid logo object key");
        }
        return resolved;
    }
}
