package com.invextract.invoice_extractor.adapter.storage;

import com.invextract.invoice_extractor.config.InvoiceProperties;
import com.invextract.invoice_extractor.exception.StorageException;
import com.invextract.invoice_extractor.port.StoragePort;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.UUID;

@Component
public class LocalStorageAdapter implements StoragePort {

    private final Path baseStoragePath;
    private final Path imagesPath;
    private final Path artifactsPath;

    public LocalStorageAdapter(InvoiceProperties properties) {
        this.baseStoragePath = Paths.get(properties.getStorage().getBaseDir()).toAbsolutePath().normalize();
        this.imagesPath = this.baseStoragePath.resolve("images");
        this.artifactsPath = this.baseStoragePath.resolve("artifacts");
        initDirectories();
    }

    private void initDirectories() {
        try {
            Files.createDirectories(imagesPath);
            Files.createDirectories(artifactsPath);
        } catch (IOException e) {
            throw new StorageException("Failed to initialize storage directories: " + e.getMessage(), e);
        }
    }

    @Override
    public String storeImage(String originalFilename, byte[] content, String mimeType) {
        try {
            String extension = extractExtension(originalFilename, mimeType);
            String filename = UUID.randomUUID() + extension;
            Path targetFile = imagesPath.resolve(filename);
            Files.write(targetFile, content, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            return "images/" + filename;
        } catch (IOException e) {
            throw new StorageException("Failed to store image: " + e.getMessage(), e);
        }
    }

    @Override
    public byte[] getImage(String storageKey) {
        try {
            Path file = resolveSafe(storageKey);
            if (!Files.exists(file)) {
                throw new StorageException("Image file not found: " + storageKey);
            }
            return Files.readAllBytes(file);
        } catch (IOException e) {
            throw new StorageException("Failed to read image: " + e.getMessage(), e);
        }
    }

    @Override
    public String storeArtifact(String name, String content, String version) {
        try {
            String safeName = (name != null ? name.replaceAll("[^a-zA-Z0-9._-]", "_") : "artifact") + "_" + UUID.randomUUID() + ".json";
            Path targetFile = artifactsPath.resolve(safeName);
            Files.writeString(targetFile, content, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
            return "artifacts/" + safeName;
        } catch (IOException e) {
            throw new StorageException("Failed to store artifact: " + e.getMessage(), e);
        }
    }

    @Override
    public String getArtifact(String storageKey) {
        try {
            Path file = resolveSafe(storageKey);
            if (!Files.exists(file)) {
                throw new StorageException("Artifact file not found: " + storageKey);
            }
            return Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new StorageException("Failed to read artifact: " + e.getMessage(), e);
        }
    }

    private Path resolveSafe(String relativeKey) {
        Path resolved = baseStoragePath.resolve(relativeKey).normalize();
        if (!resolved.startsWith(baseStoragePath)) {
            throw new StorageException("Path traversal attempt detected: " + relativeKey);
        }
        return resolved;
    }

    private String extractExtension(String originalFilename, String mimeType) {
        if (originalFilename != null && originalFilename.contains(".")) {
            String ext = originalFilename.substring(originalFilename.lastIndexOf(".")).toLowerCase();
            if (ext.equals(".jpg") || ext.equals(".jpeg") || ext.equals(".png") || ext.equals(".pdf")) {
                return ext;
            }
        }
        if ("image/png".equalsIgnoreCase(mimeType)) {
            return ".png";
        }
        if ("application/pdf".equalsIgnoreCase(mimeType)) {
            return ".pdf";
        }
        return ".jpg";
    }
}
