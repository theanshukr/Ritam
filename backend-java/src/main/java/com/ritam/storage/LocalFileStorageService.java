package com.ritam.storage;

import com.ritam.common.exception.BadRequestException;
import com.ritam.common.exception.ResourceNotFoundException;
import com.ritam.config.RitamProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;

@Slf4j
@Service
@ConditionalOnProperty(name = "ritam.storage.provider", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageService implements ObjectStorageService {

    private final Path rootDir;

    public LocalFileStorageService(RitamProperties properties) {
        this.rootDir = Paths.get(properties.getStorage().getLocal().getBasePath())
                .toAbsolutePath()
                .normalize();
        try {
            Files.createDirectories(this.rootDir);
        } catch (IOException ex) {
            throw new IllegalStateException("Could not initialize local storage directory", ex);
        }
    }

    @Override
    public String upload(String objectKey, byte[] data, String contentType) {
        if (data == null || data.length == 0) {
            throw new BadRequestException("Cannot store empty file");
        }
        Path target = resolveSafePath(objectKey);
        if (Files.exists(target)) {
            throw new BadRequestException("Duplicate object key already exists: " + objectKey);
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, data, StandardOpenOption.CREATE_NEW);
            // Return relative logical URI — never expose absolute host filesystem path
            return "local://ritam/" + normalizeKey(objectKey);
        } catch (IOException ex) {
            log.error("Local storage write failed for {}: {}", objectKey, ex.getMessage());
            throw new BadRequestException("Failed to write file to local storage");
        }
    }

    @Override
    public InputStream download(String objectKey) {
        Path target = resolveSafePath(objectKey);
        if (!Files.exists(target) || !Files.isRegularFile(target)) {
            throw new ResourceNotFoundException("Stored object not found: " + objectKey);
        }
        try {
            return Files.newInputStream(target, StandardOpenOption.READ);
        } catch (IOException ex) {
            throw new BadRequestException("Failed to read stored object");
        }
    }

    @Override
    public void delete(String objectKey) {
        Path target = resolveSafePath(objectKey);
        try {
            Files.deleteIfExists(target);
        } catch (IOException ex) {
            throw new BadRequestException("Failed to delete stored object");
        }
    }

    @Override
    public boolean exists(String objectKey) {
        Path target = resolveSafePath(objectKey);
        return Files.exists(target) && Files.isRegularFile(target);
    }

    private Path resolveSafePath(String objectKey) {
        String clean = normalizeKey(objectKey);
        Path resolved = rootDir.resolve(clean).normalize();
        if (!resolved.startsWith(rootDir)) {
            throw new BadRequestException("Invalid object key: path traversal detected");
        }
        return resolved;
    }

    private String normalizeKey(String objectKey) {
        if (objectKey == null || objectKey.isBlank() || objectKey.contains("\0")) {
            throw new BadRequestException("Invalid object key");
        }
        String trimmed = objectKey.replace('\\', '/').replaceAll("^/+", "");
        if (trimmed.contains("..")) {
            throw new BadRequestException("Invalid object key: '..' is not allowed");
        }
        return trimmed;
    }
}
