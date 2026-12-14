package com.aidesign.common.storage;

import com.aidesign.common.exception.DomainException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Locale;

@RestController
@RequestMapping("/api/files")
public class FileController {

    private final StorageService storageService;

    public FileController(StorageService storageService) {
        this.storageService = storageService;
    }

    @GetMapping("/covers/{filename}")
    public ResponseEntity<Resource> getBuiltInCover(@PathVariable String filename) {
        if (filename == null || !filename.matches("[a-zA-Z0-9._-]+")) {
            throw DomainException.badRequest("INVALID_FILENAME", "Invalid cover filename");
        }
        ClassPathResource resource = new ClassPathResource("covers/" + filename);
        if (!resource.exists()) {
            throw DomainException.notFound("FILE_NOT_FOUND", "Cover image not found");
        }
        return ResponseEntity.ok()
                .contentType(resolveMediaType(filename))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(24)))
                .body(resource);
    }

    @GetMapping("/{category}/{filename}")
    public ResponseEntity<Resource> getUploadedFile(
            @PathVariable String category,
            @PathVariable String filename) {
        if (category == null || !category.matches("[a-zA-Z0-9_-]{1,32}")
                || filename == null || !filename.matches("[a-zA-Z0-9._-]+")) {
            throw DomainException.badRequest("INVALID_FILENAME", "Invalid file path");
        }
        Path path = storageService.resolveStoredPathFromUrl("/api/files/" + category + "/" + filename);
        if (!Files.exists(path) || !Files.isRegularFile(path)) {
            throw DomainException.notFound("FILE_NOT_FOUND", "File not found");
        }
        return ResponseEntity.ok()
                .contentType(resolveMediaType(filename))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)))
                .body(new FileSystemResource(path));
    }

    private MediaType resolveMediaType(String filename) {
        String lower = filename.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".svg")) {
            return MediaType.valueOf("image/svg+xml");
        }
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) {
            return MediaType.IMAGE_JPEG;
        }
        if (lower.endsWith(".webp")) {
            return MediaType.valueOf("image/webp");
        }
        return MediaType.IMAGE_PNG;
    }
}
