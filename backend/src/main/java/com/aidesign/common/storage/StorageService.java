package com.aidesign.common.storage;

import com.aidesign.common.exception.DomainException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class StorageService {

    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;
    private static final DateTimeFormatter DATE_PREFIX = DateTimeFormatter.BASIC_ISO_DATE;

    private static final Map<String, String> ALLOWED_CONTENT_TYPES = Map.of(
            "image/jpeg", "jpg",
            "image/jpg", "jpg",
            "image/png", "png",
            "image/webp", "webp"
    );

    private static final Map<String, String> EXT_TO_MIME = Map.of(
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png",
            "webp", "image/webp"
    );

    private final Path uploadRoot;

    public StorageService(@Value("${app.storage.upload-dir:./uploads}") String uploadDir) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to initialize upload directory: " + this.uploadRoot, ex);
        }
    }

    public StoredImage storeUploadedImage(MultipartFile file, String category) {
        if (file == null || file.isEmpty()) {
            throw DomainException.badRequest("EMPTY_FILE", "Image file is required");
        }
        if (file.getSize() > MAX_IMAGE_BYTES) {
            throw DomainException.badRequest("FILE_TOO_LARGE", "Image file size must not exceed 10 MB");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            throw DomainException.badRequest("FILE_READ_ERROR", "Failed to read uploaded image");
        }
        if (bytes.length == 0 || bytes.length > MAX_IMAGE_BYTES) {
            throw DomainException.badRequest("FILE_TOO_LARGE", "Image file size must be between 1 byte and 10 MB");
        }

        String extension = resolveValidatedExtension(file.getContentType(), file.getOriginalFilename(), bytes);
        String url = storeBytes(bytes, category, extension);
        String mimeType = EXT_TO_MIME.getOrDefault(extension, "image/png");
        return new StoredImage(url, extension, mimeType, bytes);
    }

    public String storeBytes(byte[] bytes, String category, String extension) {
        if (bytes == null || bytes.length == 0) {
            throw DomainException.badRequest("EMPTY_FILE", "Image content cannot be empty");
        }
        String safeCategory = sanitizeSegment(category);
        String safeExt = sanitizeExtension(extension);
        String filename = DATE_PREFIX.format(LocalDate.now()) + "_" + UUID.randomUUID().toString().replace("-", "") + "." + safeExt;

        Path categoryDir = uploadRoot.resolve(safeCategory).normalize();
        if (!categoryDir.startsWith(uploadRoot)) {
            throw DomainException.badRequest("INVALID_PATH", "Invalid storage category");
        }
        try {
            Files.createDirectories(categoryDir);
            Path target = categoryDir.resolve(filename).normalize();
            Files.write(target, bytes);
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to persist file under " + categoryDir, ex);
        }
        return "/api/files/" + safeCategory + "/" + filename;
    }

    public Path resolveStoredPathFromUrl(String fileUrl) {
        if (fileUrl == null || !fileUrl.startsWith("/api/files/")) {
            throw DomainException.badRequest("INVALID_FILE_URL", "Unsupported file URL: " + fileUrl);
        }
        String relative = fileUrl.substring("/api/files/".length());
        if (relative.isBlank() || relative.contains("..") || relative.startsWith("/")) {
            throw DomainException.badRequest("INVALID_FILE_URL", "Invalid file path");
        }
        Path resolved = uploadRoot.resolve(relative).normalize();
        if (!resolved.startsWith(uploadRoot)) {
            throw DomainException.badRequest("INVALID_FILE_URL", "Path escapes upload root");
        }
        return resolved;
    }

    public byte[] readBytesFromUrl(String fileUrl) {
        Path path = resolveStoredPathFromUrl(fileUrl);
        try {
            return Files.readAllBytes(path);
        } catch (IOException ex) {
            throw DomainException.notFound("FILE_NOT_FOUND", "Stored file could not be read");
        }
    }

    public String detectExtensionFromUrl(String fileUrl) {
        if (fileUrl == null) {
            return "png";
        }
        int dot = fileUrl.lastIndexOf('.');
        if (dot < 0 || dot == fileUrl.length() - 1) {
            return "png";
        }
        return sanitizeExtension(fileUrl.substring(dot + 1));
    }

    private String resolveValidatedExtension(String contentType, String originalFilename, byte[] bytes) {
        String magicExt = detectMagicExtension(bytes);
        if (magicExt == null) {
            throw DomainException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, and WEBP images are supported");
        }
        if (contentType != null && !contentType.isBlank()) {
            String normalizedType = contentType.toLowerCase(Locale.ROOT).split(";")[0].trim();
            if (!ALLOWED_CONTENT_TYPES.containsKey(normalizedType) && !"application/octet-stream".equals(normalizedType)) {
                throw DomainException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, and WEBP images are supported");
            }
        }
        if (originalFilename != null && originalFilename.contains(".")) {
            String ext = originalFilename.substring(originalFilename.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
            if (!EXT_TO_MIME.containsKey(ext)) {
                throw DomainException.badRequest("UNSUPPORTED_FILE_TYPE", "Only JPG, PNG, and WEBP images are supported");
            }
        }
        return magicExt;
    }

    private String detectMagicExtension(byte[] bytes) {
        if (bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 'P'
                && bytes[2] == 'N'
                && bytes[3] == 'G') {
            return "png";
        }
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xFF
                && (bytes[1] & 0xFF) == 0xD8
                && (bytes[2] & 0xFF) == 0xFF) {
            return "jpg";
        }
        if (bytes.length >= 12
                && bytes[0] == 'R' && bytes[1] == 'I' && bytes[2] == 'F' && bytes[3] == 'F'
                && bytes[8] == 'W' && bytes[9] == 'E' && bytes[10] == 'B' && bytes[11] == 'P') {
            return "webp";
        }
        return null;
    }

    private String sanitizeSegment(String segment) {
        if (segment == null || !segment.matches("[a-zA-Z0-9_-]{1,32}")) {
            throw DomainException.badRequest("INVALID_PATH", "Invalid storage category");
        }
        return segment.toLowerCase(Locale.ROOT);
    }

    private String sanitizeExtension(String ext) {
        String lower = ext == null ? "png" : ext.toLowerCase(Locale.ROOT).trim();
        return switch (lower) {
            case "jpg", "jpeg" -> "jpg";
            case "webp" -> "webp";
            default -> "png";
        };
    }

    public record StoredImage(String url, String extension, String mimeType, byte[] bytes) {
    }
}
