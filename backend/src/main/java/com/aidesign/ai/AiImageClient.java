package com.aidesign.ai;

import com.aidesign.common.exception.DomainException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@Component
public class AiImageClient {

    private static final int INPUT_MAX_EDGE = 1024;
    private static final int INPUT_MAX_BYTES = 2 * 1024 * 1024;

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;
    private final String protocol;

    public AiImageClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${app.ai.image.base-url:}") String baseUrl,
            @Value("${app.ai.image.api-key:}") String apiKey,
            @Value("${app.ai.image.model:qwen-image-3.0}") String model,
            @Value("${app.ai.image.protocol:OPENAI}") String protocol,
            @Value("${app.ai.image.timeout-ms:180000}") int timeoutMs) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(timeoutMs))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = restClientBuilder.requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "" : model.trim();
        this.protocol = protocol == null ? "OPENAI" : protocol.trim();
    }

    /**
     * Generates a PNG image. Supports both text-to-image (referenceImageBytes == null)
     * and image-to-image / style transfer / whiteboard sketch redraw (referenceImageBytes != null).
     */
    public byte[] generateImage(String prompt, byte[] referenceImageBytes, String referenceExtension, String aspectRatio) {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            throw DomainException.badGateway("AI_IMAGE_NOT_CONFIGURED",
                    "AI image generation service is not configured");
        }
        String cleanedPrompt = prompt == null ? "" : prompt.trim();
        if (cleanedPrompt.isEmpty()) {
            throw DomainException.badRequest("INVALID_PROMPT", "Image generation prompt cannot be blank");
        }
        try {
            byte[] result = switch (protocol.toUpperCase(Locale.ROOT)) {
                case "GEMINI" -> generateWithGemini(cleanedPrompt, referenceImageBytes, referenceExtension);
                case "OPENAI" -> generateWithOpenAi(cleanedPrompt, referenceImageBytes, referenceExtension, aspectRatio);
                default -> generateWithCustom(cleanedPrompt, referenceImageBytes, referenceExtension, aspectRatio);
            };
            return toPng(result);
        } catch (DomainException ex) {
            throw ex;
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_IMAGE_SERVICE_ERROR",
                    "AI image generation failed: " + ex.getMessage());
        }
    }

    /**
     * Convenience wrapper for image style transfer / composition-preserving restyling.
     */
    public byte[] applyStyleTransfer(byte[] sourceImageBytes, String sourceExtension, String stylePrompt) {
        String prompt = "请以这张图片为基础进行风格迁移：保持原图的构图、主体位置与画面比例不变，"
                + "只改变艺术风格与质感。风格要求：" + stylePrompt + "。直接输出处理后的图片。";
        return generateImage(prompt, sourceImageBytes, sourceExtension, null);
    }

    private byte[] generateWithCustom(String prompt, byte[] referenceImageBytes, String referenceExtension, String aspectRatio) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("stylePrompt", prompt);
        payload.put("prompt", prompt);
        if (aspectRatio != null && !aspectRatio.isBlank()) {
            payload.put("aspectRatio", aspectRatio.trim());
        }
        if (referenceImageBytes != null && referenceImageBytes.length > 0) {
            payload.put("imageBase64", Base64.getEncoder().encodeToString(referenceImageBytes));
            payload.put("imageFormat", referenceExtension == null ? "png" : referenceExtension);
            payload.put("preserveComposition", true);
        }

        StyleTransferApiResponse response = restClient.post()
                .uri(baseUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(payload)
                .retrieve()
                .body(StyleTransferApiResponse.class);

        if (response == null || response.imageBase64() == null || response.imageBase64().isBlank()) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned empty output");
        }
        return Base64.getDecoder().decode(response.imageBase64());
    }

    private byte[] generateWithOpenAi(String prompt, byte[] referenceImageBytes, String referenceExtension, String aspectRatio) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("prompt", prompt);

        String resolvedSize = mapAspectRatioToSize(aspectRatio);
        if (resolvedSize != null) {
            body.put("size", resolvedSize);
        }

        if (referenceImageBytes != null && referenceImageBytes.length > 0) {
            PreparedImage prepared;
            try {
                prepared = prepareInputImage(referenceImageBytes, referenceExtension);
            } catch (IOException ex) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to process the reference image");
            }
            String dataUri = "data:" + prepared.mimeType() + ";base64,"
                    + Base64.getEncoder().encodeToString(prepared.bytes());
            body.put("image", dataUri);
        }

        byte[] payload;
        try {
            payload = objectMapper.writeValueAsBytes(body);
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to build AI image request");
        }

        String endpoint = baseUrl.endsWith("/images/generations")
                ? baseUrl
                : baseUrl + "/images/generations";

        byte[] raw = restClient.post()
                .uri(URI.create(endpoint))
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(payload)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    byte[] responseBytes = response.getBody().readAllBytes();
                    if (status >= 400) {
                        throw DomainException.badGateway("AI_IMAGE_SERVICE_ERROR",
                                "AI image service returned HTTP " + status);
                    }
                    return responseBytes;
                });

        if (raw == null || raw.length == 0) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned empty response");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(raw);
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to parse AI image response");
        }

        for (JsonNode item : root.path("data")) {
            String b64 = item.path("b64_json").asText("");
            if (!b64.isBlank()) {
                return Base64.getDecoder().decode(b64);
            }
            String imageUrl = item.path("url").asText("");
            if (!imageUrl.isBlank()) {
                return downloadImage(imageUrl);
            }
        }
        throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned no image output");
    }

    private byte[] generateWithGemini(String prompt, byte[] referenceImageBytes, String referenceExtension) {
        List<Map<String, Object>> parts = new ArrayList<>();
        parts.add(Map.of("text", prompt));
        if (referenceImageBytes != null && referenceImageBytes.length > 0) {
            PreparedImage prepared;
            try {
                prepared = prepareInputImage(referenceImageBytes, referenceExtension);
            } catch (IOException ex) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to process the reference image");
            }
            parts.add(Map.of("inline_data", Map.of(
                    "mime_type", prepared.mimeType(),
                    "data", Base64.getEncoder().encodeToString(prepared.bytes())
            )));
        }

        Map<String, Object> body = Map.of(
                "contents", List.of(Map.of("parts", parts)),
                "generationConfig", Map.of("responseModalities", List.of("TEXT", "IMAGE"))
        );

        byte[] payload;
        try {
            payload = objectMapper.writeValueAsBytes(body);
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to build AI image request");
        }

        byte[] raw = restClient.post()
                .uri(baseUrl + "/v1beta/models/" + model + ":generateContent?key=" + apiKey)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    byte[] responseBytes = response.getBody().readAllBytes();
                    if (status >= 400) {
                        throw DomainException.badGateway("AI_IMAGE_SERVICE_ERROR",
                                "AI image service returned HTTP " + status);
                    }
                    return responseBytes;
                });

        if (raw == null || raw.length == 0) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned empty response");
        }

        JsonNode root;
        try {
            root = objectMapper.readTree(raw);
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to parse AI image response");
        }

        for (JsonNode candidate : root.path("candidates")) {
            for (JsonNode part : candidate.path("content").path("parts")) {
                JsonNode inline = part.has("inlineData") ? part.path("inlineData") : part.path("inline_data");
                String data = inline.path("data").asText("");
                if (!data.isBlank()) {
                    return Base64.getDecoder().decode(data);
                }
            }
        }
        throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned no image output");
    }

    private byte[] downloadImage(String imageUrl) {
        byte[] bytes = restClient.get()
                .uri(URI.create(imageUrl))
                .exchange((request, response) -> {
                    int status = response.getStatusCode().value();
                    byte[] responseBytes = response.getBody().readAllBytes();
                    if (status >= 400) {
                        throw DomainException.badGateway("AI_IMAGE_SERVICE_ERROR",
                                "Failed to download generated image (HTTP " + status + ")");
                    }
                    return responseBytes;
                });
        if (bytes == null || bytes.length == 0) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Generated image URL returned empty body");
        }
        return bytes;
    }

    private String mapAspectRatioToSize(String aspectRatio) {
        if (aspectRatio == null || aspectRatio.isBlank()) {
            return null;
        }
        return switch (aspectRatio.trim()) {
            case "1:1" -> "1024x1024";
            case "9:16" -> "768x1344";
            case "16:9" -> "1344x768";
            case "3:4" -> "896x1152";
            case "4:3" -> "1152x896";
            default -> null;
        };
    }

    private PreparedImage prepareInputImage(byte[] sourceImageBytes, String sourceExtension) throws IOException {
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(sourceImageBytes));
        if (image == null) {
            return new PreparedImage(sourceImageBytes, mimeType(sourceExtension));
        }
        int width = image.getWidth();
        int height = image.getHeight();
        int longestEdge = Math.max(width, height);
        if (longestEdge <= INPUT_MAX_EDGE && sourceImageBytes.length <= INPUT_MAX_BYTES) {
            return new PreparedImage(sourceImageBytes, mimeType(sourceExtension));
        }

        double scale = Math.min(1.0, (double) INPUT_MAX_EDGE / longestEdge);
        int targetWidth = Math.max(1, (int) Math.round(width * scale));
        int targetHeight = Math.max(1, (int) Math.round(height * scale));
        BufferedImage rgb = new BufferedImage(targetWidth, targetHeight, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        graphics.setColor(Color.WHITE);
        graphics.fillRect(0, 0, targetWidth, targetHeight);
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(image, 0, 0, targetWidth, targetHeight, null);
        graphics.dispose();

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(rgb, "jpg", out);
        return new PreparedImage(out.toByteArray(), "image/jpeg");
    }

    private String mimeType(String extension) {
        return switch (extension == null ? "" : extension.toLowerCase(Locale.ROOT)) {
            case "jpg", "jpeg" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "image/png";
        };
    }

    private byte[] toPng(byte[] bytes) throws IOException {
        if (isPng(bytes)) {
            return bytes;
        }
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
        if (image == null) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI image service returned an unreadable image");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return out.toByteArray();
    }

    private boolean isPng(byte[] bytes) {
        return bytes.length >= 8
                && (bytes[0] & 0xFF) == 0x89
                && bytes[1] == 'P'
                && bytes[2] == 'N'
                && bytes[3] == 'G'
                && bytes[4] == 0x0D
                && bytes[5] == 0x0A
                && bytes[6] == 0x1A
                && bytes[7] == 0x0A;
    }

    private record PreparedImage(byte[] bytes, String mimeType) {
    }

    public record StyleTransferApiResponse(String imageBase64) {
    }
}
