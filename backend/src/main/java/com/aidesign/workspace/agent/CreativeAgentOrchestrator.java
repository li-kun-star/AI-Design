package com.aidesign.workspace.agent;

import com.aidesign.ai.AiCallAuditService;
import com.aidesign.ai.AiCapability;
import com.aidesign.ai.AiImageClient;
import com.aidesign.common.exception.DomainException;
import com.aidesign.common.storage.StorageService;
import com.aidesign.style.StyleStatus;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.User;
import com.aidesign.user.UserCreditService;
import com.aidesign.user.UserRepository;
import com.aidesign.workspace.CreativeSession;
import com.aidesign.workspace.CreativeSessionRepository;
import com.aidesign.workspace.SenderType;
import com.aidesign.workspace.SessionArtifact;
import com.aidesign.workspace.SessionArtifactRepository;
import com.aidesign.workspace.SessionAttachment;
import com.aidesign.workspace.SessionAttachmentRepository;
import com.aidesign.workspace.SessionMessage;
import com.aidesign.workspace.SessionMessageRepository;
import com.aidesign.workspace.SessionRuntimeRegistry.AgentRunTask;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionMessageDto;
import com.aidesign.workspace.dto.ToolStepDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.ReActAgent;
import io.agentscope.core.event.AgentEvent;
import io.agentscope.core.event.AgentResultEvent;
import io.agentscope.core.event.ModelCallEndEvent;
import io.agentscope.core.event.TextBlockDeltaEvent;
import io.agentscope.core.message.Base64Source;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.MsgRole;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import io.agentscope.core.tool.Toolkit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Service
public class CreativeAgentOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(CreativeAgentOrchestrator.class);

    private final Model chatModel;
    private final CreativeAgentPromptFactory promptFactory;
    private final CreativeSessionRepository sessionRepository;
    private final SessionMessageRepository messageRepository;
    private final SessionAttachmentRepository attachmentRepository;
    private final SessionArtifactRepository artifactRepository;
    private final StyleTemplateRepository styleTemplateRepository;
    private final UserRepository userRepository;
    private final StorageService storageService;
    private final AiImageClient aiImageClient;
    private final UserCreditService userCreditService;
    private final AiCallAuditService auditService;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;
    private final int maxIters;
    private final int historyWindow;
    private final int tokensPerCredit;
    private final int imageToolCredits;

    public CreativeAgentOrchestrator(
            Model chatModel,
            CreativeAgentPromptFactory promptFactory,
            CreativeSessionRepository sessionRepository,
            SessionMessageRepository messageRepository,
            SessionAttachmentRepository attachmentRepository,
            SessionArtifactRepository artifactRepository,
            StyleTemplateRepository styleTemplateRepository,
            UserRepository userRepository,
            StorageService storageService,
            AiImageClient aiImageClient,
            UserCreditService userCreditService,
            AiCallAuditService auditService,
            TransactionTemplate transactionTemplate,
            ObjectMapper objectMapper,
            @Value("${app.ai.agent.max-iters:5}") int maxIters,
            @Value("${app.ai.agent.history-window:30}") int historyWindow,
            @Value("${app.ai.billing.tokens-per-credit:1000}") int tokensPerCredit,
            @Value("${app.ai.billing.image-tool-credits:2}") int imageToolCredits) {
        this.chatModel = chatModel;
        this.promptFactory = promptFactory;
        this.sessionRepository = sessionRepository;
        this.messageRepository = messageRepository;
        this.attachmentRepository = attachmentRepository;
        this.artifactRepository = artifactRepository;
        this.styleTemplateRepository = styleTemplateRepository;
        this.userRepository = userRepository;
        this.storageService = storageService;
        this.aiImageClient = aiImageClient;
        this.userCreditService = userCreditService;
        this.auditService = auditService;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
        this.maxIters = Math.max(1, maxIters);
        this.historyWindow = Math.max(4, historyWindow);
        this.tokensPerCredit = Math.max(1, tokensPerCredit);
        this.imageToolCredits = Math.max(0, imageToolCredits);
    }

    public void execute(AgentRunTask task, AgentRunCallbacks callbacks) {
        long startNs = System.nanoTime();
        try {
            userCreditService.requireMinimumCredits(task.triggerUserId(), 1);
        } catch (DomainException ex) {
            callbacks.onFailed(ex.getCode(), ex.getMessage());
            return;
        }

        CreativeSession session = sessionRepository.findById(task.sessionId()).orElse(null);
        if (session == null) {
            callbacks.onFailed("SESSION_NOT_FOUND", "创意会话不存在");
            return;
        }

        callbacks.onStarted(task);

        try {
            List<SessionMessage> recentDesc = messageRepository.findBySessionIdOrderByIdDesc(
                    task.sessionId(), PageRequest.of(0, historyWindow));
            List<SessionMessage> recentAsc = new ArrayList<>(recentDesc);
            Collections.reverse(recentAsc);

            SessionMessage triggerMessage = null;
            List<SessionMessage> priorMessages = new ArrayList<>();
            for (SessionMessage msg : recentAsc) {
                if (msg.getId().equals(task.triggerMessageId())) {
                    triggerMessage = msg;
                } else if (triggerMessage == null) {
                    priorMessages.add(msg);
                }
            }
            if (triggerMessage == null) {
                triggerMessage = messageRepository.findById(task.triggerMessageId())
                        .orElseThrow(() -> DomainException.notFound("MESSAGE_NOT_FOUND", "Trigger message not found"));
            }

            Set<Long> senderIds = priorMessages.stream()
                    .map(SessionMessage::getSenderUserId)
                    .filter(id -> id != null)
                    .collect(Collectors.toSet());
            Map<Long, String> nicknames = senderIds.isEmpty()
                    ? Map.of()
                    : userRepository.findAllById(senderIds).stream()
                            .collect(Collectors.toMap(User::getId, User::getNickname));

            CreativeAgentToolkit toolImpl = new CreativeAgentToolkit(
                    task.sessionId(),
                    task.triggerUserId(),
                    task.triggerNickname(),
                    imageToolCredits,
                    styleTemplateRepository,
                    attachmentRepository,
                    sessionRepository,
                    artifactRepository,
                    storageService,
                    aiImageClient,
                    userCreditService,
                    auditService,
                    transactionTemplate,
                    objectMapper,
                    callbacks::onArtifactCreated,
                    callbacks::onCreditsUpdated
            );
            Toolkit toolkit = new Toolkit();
            toolkit.registerTool(toolImpl);

            TokenUsageTrackingHook trackingHook = new TokenUsageTrackingHook(
                    objectMapper,
                    notice -> callbacks.onToolStart(notice.stepIndex(), notice.toolName(), notice.label()),
                    callbacks::onToolResult
            );

            String sysPrompt = promptFactory.buildSystemPrompt(session.getPreset(), session.isCollabEnabled());
            ReActAgent agent = ReActAgent.builder()
                    .name("AI创意助手")
                    .sysPrompt(sysPrompt)
                    .model(chatModel)
                    .toolkit(toolkit)
                    .hook(trackingHook)
                    .maxIters(maxIters)
                    .build();

            List<Msg> historyMsgs = buildHistoryMessages(priorMessages, nicknames, session.isCollabEnabled());
            if (!historyMsgs.isEmpty()) {
                agent.observe(historyMsgs).block();
            }

            Msg currentUserMsg = buildCurrentUserMessage(task, triggerMessage, session.isCollabEnabled());
            StringBuilder streamedText = new StringBuilder();
            StringBuilder finalResultText = new StringBuilder();
            AtomicInteger eventPromptTokens = new AtomicInteger(0);
            AtomicInteger eventCompletionTokens = new AtomicInteger(0);
            AtomicInteger eventTotalTokens = new AtomicInteger(0);

            try {
                agent.streamEvents(List.of(currentUserMsg))
                        .doOnNext(event -> handleAgentEvent(
                                event,
                                streamedText,
                                finalResultText,
                                eventPromptTokens,
                                eventCompletionTokens,
                                eventTotalTokens,
                                callbacks
                        ))
                        .blockLast();
            } finally {
                agent.close();
            }

            String assistantContent = streamedText.length() > 0
                    ? streamedText.toString().trim()
                    : finalResultText.toString().trim();
            if (assistantContent.isBlank()) {
                assistantContent = "已完成本轮处理，请在右侧查看最新成品版本。";
            } else if (streamedText.length() == 0) {
                callbacks.onTextDelta(assistantContent);
            }

            int promptTokens = eventPromptTokens.get() > 0 ? eventPromptTokens.get() : trackingHook.getPromptTokens();
            int completionTokens = eventCompletionTokens.get() > 0 ? eventCompletionTokens.get() : trackingHook.getCompletionTokens();
            int totalTokens = eventTotalTokens.get() > 0 ? eventTotalTokens.get() : trackingHook.getTotalTokens();

            if (totalTokens <= 0) {
                promptTokens = estimateTokens(sysPrompt + triggerMessage.getContent() + priorMessages.size() * 40);
                completionTokens = estimateTokens(assistantContent);
                totalTokens = promptTokens + completionTokens;
            }

            int chatCreditsRequired = Math.max(1, (int) Math.ceil((double) totalTokens / tokensPerCredit));
            UserCreditService.DeductionResult deduction = userCreditService.deductCreditsUpToAvailable(
                    task.triggerUserId(), chatCreditsRequired);
            int totalCreditsCharged = deduction.actualDeducted() + toolImpl.getTotalImageCreditsCharged();

            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            auditService.recordSuccess(
                    task.triggerUserId(),
                    task.sessionId(),
                    AiCapability.AGENT_CHAT,
                    durationMs,
                    deduction.actualDeducted(),
                    promptTokens,
                    completionTokens,
                    totalTokens
            );

            List<ToolStepDto> steps = trackingHook.getCompletedSteps();
            String finalContent = assistantContent;
            int finalPromptTokens = promptTokens;
            int finalCompletionTokens = completionTokens;
            int finalTotalTokens = totalTokens;

            SessionMessage savedAssistant = transactionTemplate.execute(txStatus -> {
                SessionMessage msg = new SessionMessage();
                msg.setSessionId(task.sessionId());
                msg.setSenderType(SenderType.ASSISTANT);
                msg.setSenderUserId(null);
                msg.setContent(finalContent);
                msg.setMentionAi(false);
                msg.setToolStepsJson(serializeSteps(steps));
                msg.setPromptTokens(finalPromptTokens);
                msg.setCompletionTokens(finalCompletionTokens);
                msg.setTotalTokens(finalTotalTokens);
                msg.setCreditsCharged(totalCreditsCharged);
                SessionMessage persisted = messageRepository.save(msg);

                List<Long> artifactIds = toolImpl.getCreatedArtifactIds();
                if (!artifactIds.isEmpty()) {
                    List<SessionArtifact> artifacts = artifactRepository.findAllById(artifactIds);
                    for (SessionArtifact artifact : artifacts) {
                        artifact.setSourceMessageId(persisted.getId());
                    }
                    artifactRepository.saveAll(artifacts);
                }

                sessionRepository.touchActivity(task.sessionId(), Instant.now());
                return persisted;
            });

            callbacks.onCreditsUpdated(task.triggerUserId(), deduction.remainingCredits());
            callbacks.onCompleted(new SessionMessageDto(
                    savedAssistant.getId(),
                    savedAssistant.getSessionId(),
                    savedAssistant.getSenderType(),
                    null,
                    "AI 创意助手",
                    savedAssistant.getContent(),
                    false,
                    List.of(),
                    steps,
                    savedAssistant.getPromptTokens(),
                    savedAssistant.getCompletionTokens(),
                    savedAssistant.getTotalTokens(),
                    savedAssistant.getCreditsCharged(),
                    savedAssistant.getCreatedAt()
            ));
        } catch (Exception ex) {
            long durationMs = (System.nanoTime() - startNs) / 1_000_000L;
            log.warn("Agent execution failed for session={} runId={}: {}", task.sessionId(), task.runId(), ex.getMessage());
            auditService.recordFailure(task.triggerUserId(), task.sessionId(), AiCapability.AGENT_CHAT, durationMs, ex.getMessage());
            String code = (ex instanceof DomainException de) ? de.getCode() : "AI_SERVICE_ERROR";
            String message = (ex instanceof DomainException)
                    ? ex.getMessage()
                    : "智能体调用失败，请检查模型配置或稍后重试：" + ex.getMessage();
            callbacks.onFailed(code, message);
        }
    }

    private void handleAgentEvent(
            AgentEvent event,
            StringBuilder streamedText,
            StringBuilder finalResultText,
            AtomicInteger promptTokens,
            AtomicInteger completionTokens,
            AtomicInteger totalTokens,
            AgentRunCallbacks callbacks) {
        if (event instanceof TextBlockDeltaEvent deltaEvent) {
            String delta = deltaEvent.getDelta();
            if (delta != null && !delta.isEmpty()) {
                streamedText.append(delta);
                callbacks.onTextDelta(delta);
            }
        } else if (event instanceof ModelCallEndEvent modelEnd) {
            ChatUsage usage = modelEnd.getUsage();
            if (usage != null) {
                int in = Math.max(0, usage.getInputTokens());
                int out = Math.max(0, usage.getOutputTokens());
                int tot = Math.max(0, usage.getTotalTokens() > 0 ? usage.getTotalTokens() : in + out);
                promptTokens.addAndGet(in);
                completionTokens.addAndGet(out);
                totalTokens.addAndGet(tot);
            }
        } else if (event instanceof AgentResultEvent resultEvent) {
            Msg resultMsg = resultEvent.getResult();
            if (resultMsg != null) {
                String text = resultMsg.getTextContent();
                if (text != null && !text.isBlank()) {
                    finalResultText.setLength(0);
                    finalResultText.append(text);
                }
            }
        }
    }

    private List<Msg> buildHistoryMessages(
            List<SessionMessage> priorMessages,
            Map<Long, String> nicknames,
            boolean collabEnabled) {
        List<Msg> result = new ArrayList<>();
        for (SessionMessage msg : priorMessages) {
            if (msg.getSenderType() == SenderType.SYSTEM) {
                continue;
            }
            if (msg.getSenderType() == SenderType.USER) {
                String text = msg.getContent();
                if (collabEnabled && msg.getSenderUserId() != null) {
                    String nick = nicknames.getOrDefault(msg.getSenderUserId(), "成员");
                    text = "[" + nick + "]: " + text;
                }
                result.add(Msg.builder()
                        .role(MsgRole.USER)
                        .textContent(text)
                        .build());
            } else if (msg.getSenderType() == SenderType.ASSISTANT) {
                result.add(Msg.builder()
                        .role(MsgRole.ASSISTANT)
                        .textContent(msg.getContent())
                        .build());
            }
        }
        return result;
    }

    private Msg buildCurrentUserMessage(AgentRunTask task, SessionMessage triggerMessage, boolean collabEnabled) {
        List<ContentBlock> blocks = new ArrayList<>();
        StringBuilder contextNote = new StringBuilder();
        if (collabEnabled) {
            contextNote.append("[").append(task.triggerNickname()).append("]: ");
        }
        contextNote.append(triggerMessage.getContent());

        if (task.styleTemplateId() != null) {
            StyleTemplate style = styleTemplateRepository.findById(task.styleTemplateId()).orElse(null);
            if (style != null && style.getStatus() == StyleStatus.ENABLED) {
                contextNote.append("\n[用户快捷选择的风格模板] id=")
                        .append(style.getId())
                        .append("，名称=").append(style.getName())
                        .append("，风格描述=").append(style.getStylePrompt());
            }
        }

        Set<String> allKeys = new LinkedHashSet<>();
        if (task.attachmentKeys() != null) {
            allKeys.addAll(task.attachmentKeys());
        }
        if (task.whiteboardSnapshotKey() != null && !task.whiteboardSnapshotKey().isBlank()) {
            allKeys.add(task.whiteboardSnapshotKey().trim());
        }

        List<SessionAttachment> attachments = allKeys.isEmpty()
                ? List.of()
                : attachmentRepository.findBySessionIdAndAttachmentKeyIn(task.sessionId(), allKeys);

        if (!attachments.isEmpty()) {
            contextNote.append("\n[本轮附带图片上下文，可在 generate_image 的 referenceImageId 中引用以下 ID]：");
            for (SessionAttachment att : attachments) {
                String kindLabel = switch (att.getSourceType()) {
                    case WHITEBOARD_SNAPSHOT -> "协作白板快照（包含底图与手绘圈画标注）";
                    case ARTIFACT_REF -> "历史成品参考图";
                    case UPLOAD -> "用户上传参考图";
                };
                contextNote.append("\n- ").append(att.getAttachmentKey()).append("（").append(kindLabel).append("）");
                byte[] imageBytes = storageService.readBytesFromUrl(att.getFileUrl());
                blocks.add(ImageBlock.builder()
                        .source(Base64Source.builder()
                                .mediaType(att.getMimeType())
                                .data(Base64.getEncoder().encodeToString(imageBytes))
                                .build())
                        .build());
            }
        }

        blocks.add(0, TextBlock.builder().text(contextNote.toString()).build());

        return Msg.builder()
                .role(MsgRole.USER)
                .content(blocks)
                .build();
    }

    private int estimateTokens(String text) {
        if (text == null || text.isBlank()) {
            return 1;
        }
        return Math.max(1, (int) Math.ceil(text.length() / 2.0));
    }

    private String serializeSteps(List<ToolStepDto> steps) {
        if (steps == null || steps.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(steps);
        } catch (Exception ex) {
            return null;
        }
    }

    public interface AgentRunCallbacks {
        void onStarted(AgentRunTask task);

        void onToolStart(int stepIndex, String toolName, String label);

        void onToolResult(ToolStepDto step);

        void onTextDelta(String delta);

        void onArtifactCreated(SessionArtifactDto artifact);

        void onCreditsUpdated(Long userId, int remainingCredits);

        void onCompleted(SessionMessageDto assistantMessage);

        void onFailed(String code, String message);
    }
}
