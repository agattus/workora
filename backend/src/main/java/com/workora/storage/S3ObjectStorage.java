package com.workora.storage;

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
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;

import java.io.InputStream;
import java.net.URI;
import java.util.UUID;

@Component
@ConditionalOnProperty(name = "workora.storage.provider", havingValue = "s3")
public class S3ObjectStorage implements ObjectStorage {

    private final S3Client client;
    private final String bucket;

    public S3ObjectStorage(WorkoraProperties properties) {
        WorkoraProperties.Storage.S3 s3 = properties.getStorage().getS3();
        if (isBlank(s3.getBucket()) || isBlank(s3.getAccessKey()) || isBlank(s3.getSecretKey())) {
            throw new IllegalStateException(
                    "S3 object storage requires WORKORA_S3_BUCKET, WORKORA_S3_ACCESS_KEY, and WORKORA_S3_SECRET_KEY");
        }
        this.bucket = s3.getBucket();
        var builder = S3Client.builder()
                .region(Region.of(s3.getRegion()))
                .credentialsProvider(StaticCredentialsProvider.create(
                        AwsBasicCredentials.create(s3.getAccessKey(), s3.getSecretKey())))
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(s3.isPathStyle()).build());
        if (!isBlank(s3.getEndpoint())) {
            builder.endpointOverride(URI.create(s3.getEndpoint()));
        }
        this.client = builder.build();
    }

    @Override
    public String allocateKey(UUID tenantId, String category, String fileName) {
        return ObjectKeys.allocate(tenantId, category, fileName);
    }

    @Override
    public void put(UUID tenantId, String objectKey, InputStream body, long contentLength, String contentType) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        client.putObject(
                PutObjectRequest.builder().bucket(bucket).key(key).contentType(contentType).contentLength(contentLength).build(),
                RequestBody.fromInputStream(body, contentLength));
    }

    @Override
    public InputStream open(UUID tenantId, String objectKey) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        try {
            return client.getObject(GetObjectRequest.builder().bucket(bucket).key(key).build());
        } catch (NoSuchKeyException ex) {
            throw new IllegalStateException("Stored file is missing", ex);
        }
    }

    @Override
    public void delete(UUID tenantId, String objectKey) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        client.deleteObject(DeleteObjectRequest.builder().bucket(bucket).key(key).build());
    }

    @Override
    public boolean exists(UUID tenantId, String objectKey) {
        String key = ObjectKeys.requireTenant(tenantId, objectKey);
        try {
            client.headObject(HeadObjectRequest.builder().bucket(bucket).key(key).build());
            return true;
        } catch (NoSuchKeyException ex) {
            return false;
        } catch (S3Exception ex) {
            if (ex.statusCode() == 404) {
                return false;
            }
            throw ex;
        }
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
