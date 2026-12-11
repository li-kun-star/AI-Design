package com.aidesign.ai;

import com.aidesign.ai.dto.DesignAdviceResponse.ColorSuggestion;
import com.aidesign.common.exception.DomainException;
import com.aidesign.work.TextCategory;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class AiTextClient {

    private static final Pattern HEX_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> ALLOWED_ROLES = Set.of("PRIMARY", "SECONDARY", "ACCENT");

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public AiTextClient(
            RestClient.Builder restClientBuilder,
            ObjectMapper objectMapper,
            @Value("${app.ai.text.base-url:https://api.deepseek.com/v1}") String baseUrl,
            @Value("${app.ai.text.api-key:}") String apiKey,
            @Value("${app.ai.text.model:deepseek-chat}") String model,
            @Value("${app.ai.text.timeout-ms:30000}") int timeoutMs) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(timeoutMs);
        factory.setReadTimeout(timeoutMs);
        this.restClient = restClientBuilder.requestFactory(factory).build();
        this.objectMapper = objectMapper;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model == null ? "deepseek-chat" : model.trim();
    }

    public DesignAdvicePayload generateDesignAdvice(byte[] imageBytes, String extension) {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            throw DomainException.badGateway("AI_TEXT_NOT_CONFIGURED", "AI text/design service is not configured");
        }
        String systemPrompt = """
                You are an expert visual design advisor. Analyze the provided image and return strictly valid JSON matching:
                {"colors":[{"hex":"#RRGGBB","role":"PRIMARY|SECONDARY|ACCENT","usage":"short Chinese usage note"}],
                 "compositionTips":["short Chinese tip 1","short Chinese tip 2"]}
                Provide 3 to 5 colors and 1 to 3 concise composition tips. Output JSON only.
                """;
        String imageDataUrl = "data:image/" + ("jpg".equals(extension) ? "jpeg" : extension)
                + ";base64," + Base64.getEncoder().encodeToString(imageBytes);

        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.4,
                "messages", List.of(
                        Map.of("role", "system", "content", systemPrompt),
                        Map.of("role", "user", "content", List.of(
                                Map.of("type", "text", "text", "请分析这张图片的配色方案并给出构图建议，仅输出JSON。"),
                                Map.of("type", "image_url", "image_url", Map.of("url", imageDataUrl))
                        ))
                )
        );

        String content = invokeChatCompletions(body);
        return parseDesignAdviceJson(content);
    }

    public String generateCreativeText(TextCategory category, List<String> keywords, String contextNote) {
        if (baseUrl.isBlank() || apiKey.isBlank()) {
            throw DomainException.badGateway("AI_TEXT_NOT_CONFIGURED", "AI text creative service is not configured");
        }
        String modePrompt = category == TextCategory.STORY
                ? "请根据用户给出的关键词创作一篇富有画面感与情感张力的中文短篇创意故事（300-600字），自然融入全部关键词。"
                : "请根据用户给出的关键词撰写一段适合社交平台发布的高质感中文种草/宣传文案（150-350字），包含吸引人的开头和互动号召，自然融入全部关键词。";

        StringBuilder userPrompt = new StringBuilder("关键词：").append(String.join("、", keywords));
        if (contextNote != null && !contextNote.isBlank()) {
            userPrompt.append("\n补充说明：").append(contextNote.trim());
        }

        Map<String, Object> body = Map.of(
                "model", model,
                "temperature", 0.8,
                "messages", List.of(
                        Map.of("role", "system", "content", modePrompt),
                        Map.of("role", "user", "content", userPrompt.toString())
                )
        );

        String content = invokeChatCompletions(body);
        if (content.isBlank()) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI returned empty text content");
        }
        return content.trim();
    }

    private String invokeChatCompletions(Map<String, Object> requestBody) {
        try {
            String raw = restClient.post()
                    .uri(baseUrl + "/chat/completions")
                    .contentType(MediaType.APPLICATION_JSON)
                    .header("Authorization", "Bearer " + apiKey)
                    .body(requestBody)
                    .retrieve()
                    .body(String.class);

            if (raw == null || raw.isBlank()) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI service returned empty response");
            }
            JsonNode root = objectMapper.readTree(raw);
            JsonNode contentNode = root.path("choices").path(0).path("message").path("content");
            if (contentNode.isMissingNode() || contentNode.asText().isBlank()) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI response missing message content");
            }
            return contentNode.asText();
        } catch (DomainException ex) {
            throw ex;
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_TEXT_SERVICE_ERROR", "AI service call failed: " + ex.getMessage());
        }
    }

    private DesignAdvicePayload parseDesignAdviceJson(String rawContent) {
        try {
            String cleaned = rawContent.trim();
            if (cleaned.startsWith("```")) {
                int firstNewline = cleaned.indexOf('\n');
                int lastFence = cleaned.lastIndexOf("```");
                if (firstNewline > 0 && lastFence > firstNewline) {
                    cleaned = cleaned.substring(firstNewline + 1, lastFence).trim();
                }
            }
            JsonNode node = objectMapper.readTree(cleaned);
            JsonNode colorsNode = node.path("colors");
            JsonNode tipsNode = node.path("compositionTips");

            List<ColorSuggestion> colors = new ArrayList<>();
            if (colorsNode.isArray()) {
                for (JsonNode item : colorsNode) {
                    String hex = item.path("hex").asText("").trim();
                    String role = item.path("role").asText("").trim().toUpperCase();
                    String usage = item.path("usage").asText("").trim();
                    if (!HEX_PATTERN.matcher(hex).matches() || !ALLOWED_ROLES.contains(role) || usage.isBlank()) {
                        throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI returned invalid color suggestion format");
                    }
                    colors.add(new ColorSuggestion(hex, role, usage));
                }
            }
            if (colors.size() < 3 || colors.size() > 5) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI must return between 3 and 5 colors");
            }

            List<String> tips = new ArrayList<>();
            if (tipsNode.isArray()) {
                for (JsonNode tip : tipsNode) {
                    String text = tip.asText("").trim();
                    if (!text.isBlank()) {
                        tips.add(text);
                    }
                }
            }
            if (tips.isEmpty() || tips.size() > 3) {
                throw DomainException.badGateway("AI_INVALID_RESPONSE", "AI must return between 1 and 3 composition tips");
            }

            return new DesignAdvicePayload(colors, tips);
        } catch (DomainException ex) {
            throw ex;
        } catch (Exception ex) {
            throw DomainException.badGateway("AI_INVALID_RESPONSE", "Failed to parse AI design advice JSON");
        }
    }

    public record DesignAdvicePayload(List<ColorSuggestion> colors, List<String> compositionTips) {
    }
}
