package com.aidesign.workspace.agent;

import com.aidesign.ai.AiCallAuditService;
import com.aidesign.ai.AiCapability;
import com.aidesign.ai.AiImageClient;
import com.aidesign.common.exception.DomainException;
import com.aidesign.common.storage.StorageService;
import com.aidesign.style.StyleStatus;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.UserCreditService;
import com.aidesign.work.TextCategory;
import com.aidesign.workspace.ArtifactType;
import com.aidesign.workspace.CreativeSession;
import com.aidesign.workspace.CreativeSessionRepository;
import com.aidesign.workspace.SessionArtifact;
import com.aidesign.workspace.SessionArtifactRepository;
import com.aidesign.workspace.SessionAttachment;
import com.aidesign.workspace.SessionAttachmentRepository;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.tool.Tool;
import io.agentscope.core.tool.ToolParam;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

public class CreativeAgentToolkit {

    private final Long sessionId;
    private final Long triggerUserId;
    private final String triggerNickname;
    private final int imageToolCredits;

    private final StyleTemplateRepository styleTemplateRepository;
    private final SessionAttachmentRepository attachmentRepository;
    private final CreativeSessionRepository sessionRepository;
    private final SessionArtifactRepository artifactRepository;
    private final StorageService storageService;
    private final AiImageClient aiImageClient;
    private final UserCreditService userCreditService;
    private final AiCallAuditService auditService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final Consumer<SessionArtifactDto> onArtifactCreated;
    private final BiConsumer<Long, Integer> onCreditsUpdated;

    private final AtomicInteger totalImageCreditsCharged = new AtomicInteger(0);
    private final List<Long> createdArtifactIds = Collections.synchronizedList(new ArrayList<>());

    public CreativeAgentToolkit(
            Long sessionId,
            Long triggerUserId,
            String triggerNickname,
            int imageToolCredits,
            StyleTemplateRepository styleTemplateRepository,
            SessionAttachmentRepository attachmentRepository,
            CreativeSessionRepository sessionRepository,
            SessionArtifactRepository artifactRepository,
            StorageService storageService,
            AiImageClient aiImageClient,
            UserCreditService userCreditService,
            AiCallAuditService auditService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper,
            Consumer<SessionArtifactDto> onArtifactCreated,
            BiConsumer<Long, Integer> onCreditsUpdated) {
        this.sessionId = sessionId;
        this.triggerUserId = triggerUserId;
        this.triggerNickname = triggerNickname;
        this.imageToolCredits = imageToolCredits;
        this.styleTemplateRepository = styleTemplateRepository;
        this.attachmentRepository = attachmentRepository;
        this.sessionRepository = sessionRepository;
        this.artifactRepository = artifactRepository;
        this.storageService = storageService;
        this.aiImageClient = aiImageClient;
        this.userCreditService = userCreditService;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.onArtifactCreated = onArtifactCreated;
        this.onCreditsUpdated = onCreditsUpdated;
    }

    @Tool(name = "list_style_templates", description = "查询平台当前已启用的艺术风格模板列表，返回每个风格的 id、name 和 stylePrompt。")
    public String listStyleTemplates() {
        List<StyleTemplate> styles = styleTemplateRepository.findByStatusOrderBySortOrderAscIdAsc(StyleStatus.ENABLED);
        List<Map<String, Object>> payload = styles.stream().map(s -> {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", s.getId());
            item.put("name", s.getName());
            item.put("stylePrompt", s.getStylePrompt());
            return item;
        }).toList();
        return toJson(Map.of("count", payload.size(), "styles", payload));
    }

    @Tool(name = "generate_image", description = "调用生图模型生成或修改图片，支持文生图、图生图、风格迁移及基于白板草图/批注图的重绘，生成结果会自动作为右侧新版本成品展示。")
    public String generateImage(
            @ToolParam(name = "prompt", description = "详尽的画面生成或修改提示词，包含主体、构图、光线、色彩与风格细节", required = true)
            String prompt,
            @ToolParam(name = "referenceImageId", description = "可选，引用上下文中提供的附件 ID（如 img_1、wb_2、art_v1）作为参考图或白板重绘底图", required = false)
            String referenceImageId,
            @ToolParam(name = "styleTemplateId", description = "可选，平台启用风格模板的 ID", required = false)
            Long styleTemplateId,
            @ToolParam(name = "title", description = "可选，为本次生成的成品图命名（1-100字）", required = false)
            String title,
            @ToolParam(name = "aspectRatio", description = "可选，期望画幅比例，如 1:1、3:4、4:3、9:16、16:9", required = false)
            String aspectRatio) {
        String cleanedPrompt = prompt == null ? "" : prompt.trim();
        if (cleanedPrompt.isEmpty()) {
            return toJson(Map.of("status", "FAILED", "error", "prompt 不能为空"));
        }

        StyleTemplate style = null;
        if (styleTemplateId != null) {
            style = styleTemplateRepository.findById(styleTemplateId).orElse(null);
            if (style == null) {
                return toJson(Map.of("status", "FAILED", "error", "风格模板不存在: " + styleTemplateId));
            }
            if (style.getStatus() != StyleStatus.ENABLED) {
                return toJson(Map.of("status", "FAILED", "error", "该风格已下架，请改选其他启用风格"));
            }
        }

        byte[] referenceBytes = null;
        String referenceExt = null;
        String sourceImageUrl = null;
        if (referenceImageId != null && !referenceImageId.isBlank()) {
            String key = referenceImageId.trim();
            SessionAttachment attachment = attachmentRepository.findBySessionIdAndAttachmentKey(sessionId, key)
                    .orElse(null);
            if (attachment == null) {
                return toJson(Map.of("status", "FAILED", "error", "未找到附件 ID: " + key));
            }
            sourceImageUrl = attachment.getFileUrl();
            referenceBytes = storageService.readBytesFromUrl(sourceImageUrl);
            referenceExt = storageService.detectExtensionFromUrl(sourceImageUrl);
        }

        String effectivePrompt = style == null
                ? cleanedPrompt
                : cleanedPrompt + "\n艺术风格要求（" + style.getName() + "）：" + style.getStylePrompt();

        // Pre-deduct image tool credits atomically from trigger user
        int remainingAfterDeduct;
        try {
            remainingAfterDeduct = userCreditService.deductCredits(triggerUserId, imageToolCredits);
        } catch (DomainException ex) {
            return toJson(Map.of("status", "FAILED", "code", ex.getCode(), "error", ex.getMessage()));
        }

        long startNs = System.nanoTime();
        byte[] generatedPng;
        try {
            generatedPng = aiImageClient.generateImage(effectivePrompt, referenceBytes, referenceExt, aspectRatio);
        } catch (RuntimeException ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            int refundedRemaining = userCreditService.refundCredits(triggerUserId, imageToolCredits);
            onCreditsUpdated.accept(triggerUserId, refundedRemaining);
            auditService.recordFailure(triggerUserId, sessionId, AiCapability.IMAGE_GENERATION, durationMs, ex.getMessage());
            return toJson(Map.of("status", "FAILED", "error", "生图服务调用失败（已自动退还 " + imageToolCredits + " 点）：" + ex.getMessage()));
        }

        long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
        String storedUrl = storageService.storeBytes(generatedPng, "generated", "png");
        String resolvedTitle = resolveTitle(title, style != null ? style.getName() + " 创意作品" : "AI 创意图像");
        StyleTemplate finalStyle = style;
        String finalSourceUrl = sourceImageUrl;

        SessionArtifact saved = transactionTemplate.execute(status -> {
            CreativeSession session = sessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> DomainException.notFound("SESSION_NOT_FOUND", "Session not found"));
            int versionNo = session.getNextArtifactVersion();
            session.setNextArtifactVersion(versionNo + 1);
            sessionRepository.save(session);

            SessionArtifact artifact = new SessionArtifact();
            artifact.setSessionId(sessionId);
            artifact.setVersionNo(versionNo);
            artifact.setArtifactType(ArtifactType.IMAGE);
            artifact.setTitle(resolvedTitle);
            artifact.setImageUrl(storedUrl);
            artifact.setSourceImageUrl(finalSourceUrl);
            artifact.setStyleTemplateId(finalStyle != null ? finalStyle.getId() : null);
            artifact.setCreatedByUserId(triggerUserId);
            return artifactRepository.save(artifact);
        });

        totalImageCreditsCharged.addAndGet(imageToolCredits);
        createdArtifactIds.add(saved.getId());
        auditService.recordSuccess(triggerUserId, sessionId, AiCapability.IMAGE_GENERATION, durationMs, imageToolCredits, 0, 0, 0);

        SessionArtifactDto dto = SessionArtifactDto.from(
                saved,
                finalStyle != null ? finalStyle.getName() : null,
                triggerNickname
        );
        onCreditsUpdated.accept(triggerUserId, remainingAfterDeduct);
        onArtifactCreated.accept(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "SUCCESS");
        result.put("artifactVersion", saved.getVersionNo());
        result.put("artifactId", saved.getId());
        result.put("title", saved.getTitle());
        result.put("imageUrl", saved.getImageUrl());
        result.put("creditsCharged", imageToolCredits);
        return toJson(result);
    }

    @Tool(name = "publish_copy_version", description = "将正式创作或修改完成的创意故事或社媒文案保存为右侧新版本成品。仅在输出正式稿或改稿时调用，日常讨论不要调用。")
    public String publishCopyVersion(
            @ToolParam(name = "category", description = "文案分类：STORY（创意故事）或 COPYWRITING（社媒文案）", required = true)
            String category,
            @ToolParam(name = "title", description = "文案作品标题（1-100字）", required = true)
            String title,
            @ToolParam(name = "content", description = "完整文案正文（1-5000字）", required = true)
            String content,
            @ToolParam(name = "keywords", description = "可选，逗号分隔的主题关键词（总长不超过100字）", required = false)
            String keywords) {
        long startNs = System.nanoTime();
        String cleanedContent = content == null ? "" : content.trim();
        if (cleanedContent.isEmpty() || cleanedContent.length() > 5000) {
            return toJson(Map.of("status", "FAILED", "error", "文案正文长度需在 1-5000 字之间"));
        }
        TextCategory resolvedCategory = parseTextCategory(category);
        String resolvedTitle = resolveTitle(title, resolvedCategory == TextCategory.STORY ? "创意故事稿" : "社媒文案稿");
        String cleanedKeywords = trimMax(keywords, 100);

        SessionArtifact saved = transactionTemplate.execute(status -> {
            CreativeSession session = sessionRepository.findByIdForUpdate(sessionId)
                    .orElseThrow(() -> DomainException.notFound("SESSION_NOT_FOUND", "Session not found"));
            int versionNo = session.getNextArtifactVersion();
            session.setNextArtifactVersion(versionNo + 1);
            sessionRepository.save(session);

            SessionArtifact artifact = new SessionArtifact();
            artifact.setSessionId(sessionId);
            artifact.setVersionNo(versionNo);
            artifact.setArtifactType(ArtifactType.TEXT);
            artifact.setTitle(resolvedTitle);
            artifact.setTextCategory(resolvedCategory);
            artifact.setTextContent(cleanedContent);
            artifact.setKeywords(cleanedKeywords);
            artifact.setCreatedByUserId(triggerUserId);
            return artifactRepository.save(artifact);
        });

        long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
        createdArtifactIds.add(saved.getId());
        auditService.recordSuccess(triggerUserId, sessionId, AiCapability.COPYWRITING_DRAFT, durationMs, 0, 0, 0, 0);

        SessionArtifactDto dto = SessionArtifactDto.from(saved, null, triggerNickname);
        onArtifactCreated.accept(dto);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "SUCCESS");
        result.put("artifactVersion", saved.getVersionNo());
        result.put("artifactId", saved.getId());
        result.put("title", saved.getTitle());
        result.put("category", resolvedCategory.name());
        return toJson(result);
    }

    public int getTotalImageCreditsCharged() {
        return totalImageCreditsCharged.get();
    }

    public List<Long> getCreatedArtifactIds() {
        return List.copyOf(createdArtifactIds);
    }

    private TextCategory parseTextCategory(String raw) {
        if (raw == null || raw.isBlank()) {
            return TextCategory.COPYWRITING;
        }
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if ("STORY".equals(upper) || upper.contains("故事")) {
            return TextCategory.STORY;
        }
        return TextCategory.COPYWRITING;
    }

    private String resolveTitle(String raw, String fallback) {
        String candidate = (raw == null || raw.isBlank()) ? fallback : raw.trim();
        return candidate.length() > 100 ? candidate.substring(0, 100) : candidate;
    }

    private String trimMax(String raw, int maxLen) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String trimmed = raw.trim();
        return trimmed.length() > maxLen ? trimmed.substring(0, maxLen) : trimmed;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception ex) {
            return "{\"status\":\"FAILED\",\"error\":\"serialization error\"}";
        }
    }
}
