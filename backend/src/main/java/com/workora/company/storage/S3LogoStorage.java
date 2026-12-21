package com.workora.company.storage;

import com.workora.common.config.WorkoraProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.DeleteObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;

import java.net.URI;
import java.util.List;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "workora.storage.provider", havingValue = "s3")
public class S3LogoStorage implements LogoStorage {

    private static final List<String> EXTENSIONS = List.of("png", "jpg", "jpeg", "webp");

    private final S3Client client;
    private final String bucket;

    public S3LogoStorage(WorkoraProperties properties) {
        WorkoraProperties.Storage.S3 s3 = properties.getStorage().getS3();
        if (isBlank(s3.getBucket()) || isBlank(s3.getAccessKey()) || isBlank(s3.getSecretKey())) {
            throw new IllegalStateException("S3 logo storage requires WORKORA_S3_BUCKET, WORKORA_S3_ACCESS_KEY, and WORKORA_S3_SECRET_KEY");
        }
        this.bucket = s3.getBucket();
        var builder = S3Client.builder()
                .region(Region.of(s3.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())
                ))
                .serviceConfiguration(S3Configuration.builder()
                        .pathStyleAccessEnabled(s3.isPathStyle())
                        .build());
        if (!isBlank(s3.getEndpoint())) {
            builder.endpointOverride(URI.create(s3.getEndpoint()));
        }
        this.client = builder.build();
    }

    @Override
    public String store(UUID tenantId, String extension, byte[] bytes, String contentType) {
        String key = tenantId + "/logo." + extension;
        client.putObject(
                PutObjectRequest.builder()
                        .bucket(bucket)
                        .key(key)
                        .contentType(contentType)
                        .build(),
                RequestBody.fromBytes(bytes)
        );
        return key;
    }

    @Override
    public byte[] read(String objectKey) {
        try {
            return client.getObjectAsBytes(GetObjectRequest.builder()
                    .bucket(bucket)
                    .key(normalizeKey(objectKey))
                    .build()).asByteArray();
        } catch (NoSuchKeyException ex) {
            throw new IllegalStateException("Company logo file is missing", ex);
        }
    }

    @Override
    public void delete(String objectKey) {
        client.deleteObject(DeleteObjectRequest.builder()
                .bucket(bucket)
                .key(normalizeKey(objectKey))
                .build());
    }

    @Override
    public void deleteTenantLogos(UUID tenantId) {
        for (String extension : EXTENSIONS) {
            delete(tenantId + "/logo." + extension);
        }
    }

    private String normalizeKey(String objectKey) {
        if (objectKey.startsWith("/") || objectKey.contains("..")) {
            int slash = objectKey.lastIndexOf('/');
            String file = slash >= 0 ? objectKey.substring(slash + 1) : objectKey;
            String parent = slash >= 0 ? objectKey.substring(0, slash) : "";
            int parentSlash = parent.lastIndexOf('/');
            String tenant = parentSlash >= 0 ? parent.substring(parentSlash + 1) : parent;
            return tenant + "/" + file;
        }
        return objectKey;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
