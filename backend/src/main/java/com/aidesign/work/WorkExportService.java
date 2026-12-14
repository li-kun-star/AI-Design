package com.aidesign.work;

import com.aidesign.common.exception.DomainException;
import com.aidesign.common.storage.StorageService;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Path;

@Service
public class WorkExportService {

    private final StorageService storageService;

    public WorkExportService(StorageService storageService) {
        this.storageService = storageService;
    }

    public byte[] exportWorkImage(Work work, ExportPreset preset, FrameStyle frameStyle) {
        if (work.getWorkType() == WorkType.CREATIVE_TEXT || work.getImageUrl() == null || work.getImageUrl().isBlank()) {
            throw DomainException.badRequest("EXPORT_NOT_SUPPORTED", "Only image works can be exported");
        }
        return exportImageByUrl(work.getImageUrl(), preset, frameStyle);
    }

    public byte[] exportImageByUrl(String imageUrl, ExportPreset preset, FrameStyle frameStyle) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw DomainException.badRequest("EXPORT_NOT_SUPPORTED", "Image URL is required for export");
        }
        Path imagePath = storageService.resolveStoredPathFromUrl(imageUrl);
        BufferedImage source;
        try {
            source = ImageIO.read(imagePath.toFile());
        } catch (IOException ex) {
            throw DomainException.notFound("FILE_NOT_FOUND", "Unable to load work image file");
        }
        if (source == null) {
            throw DomainException.badRequest("INVALID_IMAGE", "Stored work image cannot be decoded");
        }

        int targetWidth;
        int targetHeight;
        switch (preset) {
            case WALLPAPER_9_16 -> {
                targetWidth = 1080;
                targetHeight = 1920;
            }
            case AVATAR_FRAME_1_1 -> {
                targetWidth = 1024;
                targetHeight = 1024;
            }
            case SOCIAL_3_4 -> {
                targetWidth = 1080;
                targetHeight = 1440;
            }
            case SOCIAL_1_1 -> {
                targetWidth = 1080;
                targetHeight = 1080;
            }
            default -> throw new IllegalStateException("Unexpected preset: " + preset);
        }

        BufferedImage output = renderCenterCrop(source, targetWidth, targetHeight);

        if (preset == ExportPreset.AVATAR_FRAME_1_1) {
            FrameStyle effectiveFrame = frameStyle != null ? frameStyle : FrameStyle.CLASSIC_GOLD;
            overlayFrame(output, effectiveFrame);
        }

        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(output, "png", baos);
            return baos.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to encode exported PNG", ex);
        }
    }

    private BufferedImage renderCenterCrop(BufferedImage source, int targetW, int targetH) {
        int srcW = source.getWidth();
        int srcH = source.getHeight();
        double targetRatio = (double) targetW / targetH;
        double srcRatio = (double) srcW / srcH;

        int cropW;
        int cropH;
        if (srcRatio > targetRatio) {
            cropH = srcH;
            cropW = Math.max(1, (int) Math.round(srcH * targetRatio));
        } else {
            cropW = srcW;
            cropH = Math.max(1, (int) Math.round(srcW / targetRatio));
        }

        int cropX = Math.max(0, (srcW - cropW) / 2);
        int cropY = Math.max(0, (srcH - cropH) / 2);

        BufferedImage canvas = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = canvas.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.drawImage(source, 0, 0, targetW, targetH, cropX, cropY, cropX + cropW, cropY + cropH, null);
        } finally {
            g.dispose();
        }
        return canvas;
    }

    private void overlayFrame(BufferedImage canvas, FrameStyle frameStyle) {
        String resourcePath = "frames/" + frameStyle.name() + ".png";
        ClassPathResource resource = new ClassPathResource(resourcePath);
        try (InputStream is = resource.getInputStream()) {
            BufferedImage frame = ImageIO.read(is);
            if (frame == null) {
                throw new IllegalStateException("Frame overlay image is invalid: " + resourcePath);
            }
            Graphics2D g = canvas.createGraphics();
            try {
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(frame, 0, 0, canvas.getWidth(), canvas.getHeight(), null);
            } finally {
                g.dispose();
            }
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to load frame overlay: " + resourcePath, ex);
        }
    }
}
