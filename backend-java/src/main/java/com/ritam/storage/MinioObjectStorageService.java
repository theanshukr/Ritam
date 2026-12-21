package com.ritam.storage;

import com.ritam.common.exception.BadRequestException;
import com.ritam.config.RitamProperties;
import io.minio.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.io.InputStream;

@Slf4j
@Service
@ConditionalOnProperty(name = "ritam.storage.provider", havingValue = "minio")
@RequiredArgsConstructor
public class MinioObjectStorageService implements ObjectStorageService {

    private final MinioClient minioClient;
    private final RitamProperties properties;

    @Override
    public String upload(String objectKey, byte[] data, String contentType) {
        String bucket = properties.getStorage().getMinio().getBucket();
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder().bucket(bucket).build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder().bucket(bucket).build());
            }
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .stream(new ByteArrayInputStream(data), data.length, -1)
                    .contentType(contentType != null ? contentType : "application/octet-stream")
                    .build());
            return properties.getStorage().getMinio().getEndpoint() + "/" + bucket + "/" + objectKey;
        } catch (Exception ex) {
            log.error("MinIO upload failed for {}: {}", objectKey, ex.getMessage(), ex);
            throw new BadRequestException("Object storage upload failed: " + ex.getMessage());
        }
    }

    @Override
    public InputStream download(String objectKey) {
        String bucket = properties.getStorage().getMinio().getBucket();
        try {
            return minioClient.getObject(GetObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            log.error("MinIO download failed for {}: {}", objectKey, ex.getMessage(), ex);
            throw new BadRequestException("Object storage download failed: " + ex.getMessage());
        }
    }

    @Override
    public void delete(String objectKey) {
        String bucket = properties.getStorage().getMinio().getBucket();
        try {
            minioClient.removeObject(RemoveObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
        } catch (Exception ex) {
            throw new BadRequestException("Object storage delete failed: " + ex.getMessage());
        }
    }

    @Override
    public boolean exists(String objectKey) {
        String bucket = properties.getStorage().getMinio().getBucket();
        try {
            minioClient.statObject(StatObjectArgs.builder()
                    .bucket(bucket)
                    .object(objectKey)
                    .build());
            return true;
        } catch (Exception ex) {
            return false;
        }
    }
}
