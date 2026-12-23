package com.DM.CRM.provider;

import com.DM.CRM.exception.NotFoundException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Keeps files on the server disk under app.storage.local-path (dev: ./uploads, prod: /var/agency-crm/files).
 * Every key is checked so it can never point outside that folder.
 */
@Component
@ConditionalOnProperty(name = "app.provider.storage", havingValue = "local", matchIfMissing = true)
public class LocalFileStorageProvider implements FileStorageProvider {

    private final Path root;

    public LocalFileStorageProvider(@Value("${app.storage.local-path}") String localPath) {
        this.root = Paths.get(localPath).toAbsolutePath().normalize();
    }

    @Override
    public void save(String key, InputStream data) {
        Path target = resolve(key);
        try {
            Files.createDirectories(target.getParent());
            Files.copy(data, target);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not save file " + key, ex);
        }
    }

    @Override
    public Resource load(String key) {
        Path target = resolve(key);
        if (!Files.isRegularFile(target)) {
            throw new NotFoundException("File is missing in storage");
        }
        return new FileSystemResource(target);
    }

    @Override
    public void delete(String key) {
        try {
            Files.deleteIfExists(resolve(key));
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not delete file " + key, ex);
        }
    }

    private Path resolve(String key) {
        if (key == null || key.isBlank()) {
            throw new IllegalArgumentException("Storage key is empty");
        }
        Path path = root.resolve(key).normalize();
        if (!path.startsWith(root) || path.equals(root)) {
            throw new IllegalArgumentException("Storage key is outside the storage folder");
        }
        return path;
    }
}