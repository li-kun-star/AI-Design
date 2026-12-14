package com.aidesign.workspace;

import com.aidesign.common.exception.DomainException;
import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.JwtService;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserCreditService;
import com.aidesign.user.UserDailyActivityService;
import com.aidesign.user.UserRepository;
import com.aidesign.workspace.SessionRuntimeRegistry.AgentRunTask;
import com.aidesign.workspace.SessionRuntimeRegistry.BackgroundUpdateResult;
import com.aidesign.workspace.SessionRuntimeRegistry.ClearResult;
import com.aidesign.workspace.SessionRuntimeRegistry.CloseCollabResult;
import com.aidesign.workspace.SessionRuntimeRegistry.EnqueueResult;
import com.aidesign.workspace.SessionRuntimeRegistry.InvalidWsPayloadException;
import com.aidesign.workspace.SessionRuntimeRegistry.JoinResult;
import com.aidesign.workspace.SessionRuntimeRegistry.LeaveResult;
import com.aidesign.workspace.SessionRuntimeRegistry.NextTaskResult;
import com.aidesign.workspace.SessionRuntimeRegistry.PointDto;
import com.aidesign.workspace.SessionRuntimeRegistry.QueueSnapshot;
import com.aidesign.workspace.SessionRuntimeRegistry.StrokeCommitResult;
import com.aidesign.workspace.SessionRuntimeRegistry.UndoResult;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator.AgentRunCallbacks;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionMessageDto;
import com.aidesign.workspace.dto.SessionMessageDto.MessageAttachmentRef;
import com.aidesign.workspace.dto.ToolStepDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PreDestroy;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

@Component
public class WorkspaceWebSocketHandler extends TextWebSocketHandler {

    private static final String ATTR_SESSION_ID = "sessionId";
    private static final String ATTR_OWNER_ID = "ownerUserId";
    private static final String ATTR_USER_ID = "userId";
    private static final String ATTR_NICKNAME = "nickname";
    private static final Pattern MENTION_AI_PATTERN = Pattern.compile("(?i)(^|\\s)@ai(\\b|\\s|$|助手|智能体)");

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final UserCreditService userCreditService;
    private final UserDailyActivityService dailyActivityService;
    private final CreativeSessionRepository sessionRepository;
    private final SessionAttachmentRepository attachmentRepository;
    private final SessionMessageRepository messageRepository;
    private final WorkspaceSessionService sessionService;
    private final SessionRuntimeRegistry registry;
    private final CreativeAgentOrchestrator agentOrchestrator;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final ExecutorService agentExecutor = Executors.newCachedThreadPool();

    public WorkspaceWebSocketHandler(
            JwtService jwtService,
            UserRepository userRepository,
            UserCreditService userCreditService,
            UserDailyActivityService dailyActivityService,
            CreativeSessionRepository sessionRepository,
            SessionAttachmentRepository attachmentRepository,
            SessionMessageRepository messageRepository,
            WorkspaceSessionService sessionService,
            SessionRuntimeRegistry registry,
            CreativeAgentOrchestrator agentOrchestrator,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.userCreditService = userCreditService;
        this.dailyActivityService = dailyActivityService;
        this.sessionRepository = sessionRepository;
        this.attachmentRepository = attachmentRepository;
        this.messageRepository = messageRepository;
        this.sessionService = sessionService;
        this.registry = registry;
        this.agentOrchestrator = agentOrchestrator;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @PreDestroy
    void shutdown() {
        agentExecutor.shutdownNow();
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession wsSession) {
        URI uri = wsSession.getUri();
        if (uri == null) {
            closeQuietly(wsSession, 4004, "SESSION_NOT_FOUND");
            return;
        }
        Long sessionId = extractSessionId(uri);
        if (sessionId == null) {
            closeQuietly(wsSession, 4004, "SESSION_NOT_FOUND");
            return;
        }
        String token = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("token");
        if (token == null || token.isBlank()) {
            closeQuietly(wsSession, 4001, "UNAUTHORIZED");
            return;
        }
        AuthenticatedPrincipal principal = jwtService.parseToken(token);
        if (principal == null || !principal.isUser()) {
            closeQuietly(wsSession, 4001, "UNAUTHORIZED");
            return;
        }

        User user = userRepository.findById(principal.id()).orElse(null);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) {
            closeQuietly(wsSession, 4001, "ACCOUNT_DISABLED");
            return;
        }

        CreativeSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            closeQuietly(wsSession, 4004, "SESSION_NOT_FOUND");
            return;
        }

        boolean isOwner = session.getOwnerUserId().equals(user.getId());
        if (!isOwner && (!session.isCollabEnabled() || session.getCollabStatus() != CollabStatus.ACTIVE)) {
            closeQuietly(wsSession, 4003, "COLLAB_NOT_ACTIVE");
            return;
        }

        JoinResult join = registry.joinSession(
                sessionId,
                session.getOwnerUserId(),
                session.isCollabEnabled(),
                session.getMaxParticipants(),
                session.getWhiteboardBgUrl(),
                user.getId(),
                user.getNickname(),
                wsSession
        );
        if (!join.accepted()) {
            closeQuietly(wsSession, 4009, "ROOM_FULL");
            return;
        }

        wsSession.getAttributes().put(ATTR_SESSION_ID, sessionId);
        wsSession.getAttributes().put(ATTR_OWNER_ID, session.getOwnerUserId());
        wsSession.getAttributes().put(ATTR_USER_ID, user.getId());
        wsSession.getAttributes().put(ATTR_NICKNAME, user.getNickname());

        dailyActivityService.recordActivity(user.getId());
        touchSessionActivity(sessionId);

        sendStateSync(wsSession, session, join.participants(), join.whiteboardSeq(), join.backgroundUrl(),
                join.strokes(), join.agentRunning(), join.pendingQueueSize());

        if (session.isCollabEnabled() && !join.peerSessions().isEmpty()) {
            broadcast(join.peerSessions(), Map.of(
                    "type", "PARTICIPANT_JOINED",
                    "participants", join.participants()
            ));
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession wsSession, TextMessage message) {
        Long sessionId = (Long) wsSession.getAttributes().get(ATTR_SESSION_ID);
        Long userId = (Long) wsSession.getAttributes().get(ATTR_USER_ID);
        String nickname = (String) wsSession.getAttributes().get(ATTR_NICKNAME);
        if (sessionId == null || userId == null) {
            return;
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) {
            closeQuietly(wsSession, 4001, "ACCOUNT_DISABLED");
            return;
        }

        CreativeSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            closeQuietly(wsSession, 4004, "SESSION_NOT_FOUND");
            return;
        }
        if (!session.getOwnerUserId().equals(userId)
                && (!session.isCollabEnabled() || session.getCollabStatus() != CollabStatus.ACTIVE)) {
            closeQuietly(wsSession, 4003, "COLLAB_NOT_ACTIVE");
            return;
        }

        try {
            JsonNode root = objectMapper.readTree(message.getPayload());
            String type = root.path("type").asText("");
            switch (type) {
                case "CHAT_SEND" -> handleChatSend(wsSession, session, userId, nickname, root);
                case "WB_STROKE_DRAW" -> handleStrokeDraw(sessionId, userId, root);
                case "WB_STROKE_UNDO" -> handleStrokeUndo(sessionId, userId);
                case "WB_CANVAS_CLEAR" -> handleCanvasClear(sessionId, userId);
                case "WB_SET_BACKGROUND" -> handleSetBackground(sessionId, userId, root);
                default -> sendError(wsSession, "UNSUPPORTED_TYPE", "Unsupported message type: " + type);
            }
        } catch (InvalidWsPayloadException ex) {
            sendError(wsSession, "INVALID_PAYLOAD", ex.getMessage());
        } catch (DomainException ex) {
            sendError(wsSession, ex.getCode(), ex.getMessage());
        } catch (Exception ex) {
            sendError(wsSession, "INVALID_PAYLOAD", "Malformed WebSocket message payload");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession wsSession, CloseStatus status) {
        Long sessionId = (Long) wsSession.getAttributes().get(ATTR_SESSION_ID);
        Long ownerId = (Long) wsSession.getAttributes().get(ATTR_OWNER_ID);
        if (sessionId == null) {
            return;
        }
        LeaveResult left = registry.leaveSession(sessionId, ownerId, wsSession.getId());
        if (!left.remainingSessions().isEmpty()) {
            broadcast(left.remainingSessions(), Map.of(
                    "type", "PARTICIPANT_LEFT",
                    "participants", left.participants()
            ));
        }
    }

    public void broadcastCollabStateSync(Long sessionId) {
        CreativeSession session = sessionRepository.findById(sessionId).orElse(null);
        if (session == null) {
            return;
        }
        List<WebSocketSession> targets = registry.getAllSessions(sessionId);
        if (targets.isEmpty()) {
            return;
        }
        QueueSnapshot queue = registry.getQueueSnapshot(sessionId);
        var participants = registry.getParticipants(sessionId, session.getOwnerUserId());
        for (WebSocketSession ws : targets) {
            Map<String, Object> sync = new LinkedHashMap<>();
            sync.put("type", "COLLAB_STATE_UPDATED");
            sync.put("sessionId", session.getId());
            sync.put("collabEnabled", session.isCollabEnabled());
            sync.put("collabStatus", session.getCollabStatus().name());
            sync.put("roomCode", session.getRoomCode());
            sync.put("maxParticipants", session.getMaxParticipants());
            sync.put("participants", participants);
            sync.put("agentRunning", queue.agentRunning());
            sync.put("pendingQueueSize", queue.pendingQueueSize());
            sync.put("maxQueueSize", SessionRuntimeRegistry.MAX_PENDING_QUEUE_SIZE);
            sendPayload(ws, sync);
        }
    }

    public void notifyCollabClosed(Long sessionId, Long ownerUserId) {
        CloseCollabResult closed = registry.disconnectNonOwners(sessionId, ownerUserId);
        if (!closed.disconnectedPeers().isEmpty()) {
            Map<String, Object> msg = Map.of("type", "COLLAB_CLOSED", "reason", "OWNER_CLOSED");
            broadcast(closed.disconnectedPeers(), msg);
            for (WebSocketSession peer : closed.disconnectedPeers()) {
                closeQuietly(peer, 4004, "OWNER_CLOSED");
            }
        }
        broadcastCollabStateSync(sessionId);
    }

    public void notifySessionDeleted(Long sessionId) {
        List<WebSocketSession> all = registry.removeSession(sessionId);
        if (all.isEmpty()) {
            return;
        }
        broadcast(all, Map.of("type", "COLLAB_CLOSED", "reason", "SESSION_DELETED"));
        for (WebSocketSession ws : all) {
            closeQuietly(ws, 4004, "SESSION_DELETED");
        }
    }

    private void handleChatSend(
            WebSocketSession wsSession,
            CreativeSession session,
            Long userId,
            String nickname,
            JsonNode root) {
        String rawContent = root.path("content").asText("");
        String content = rawContent.trim();
        if (content.isEmpty() || content.length() > 2000) {
            throw new InvalidWsPayloadException("content must be 1-2000 characters");
        }
        String clientMessageId = root.has("clientMessageId") && !root.get("clientMessageId").isNull()
                ? root.get("clientMessageId").asText(null)
                : null;
        boolean explicitMention = root.path("mentionAi").asBoolean(false);
        boolean shouldTriggerAi = !session.isCollabEnabled()
                || explicitMention
                || MENTION_AI_PATTERN.matcher(content).find();

        List<String> attachmentKeys = parseAttachmentKeys(root.path("attachmentKeys"));
        String whiteboardSnapshotKey = root.has("whiteboardSnapshotKey") && !root.get("whiteboardSnapshotKey").isNull()
                ? root.get("whiteboardSnapshotKey").asText("").trim()
                : null;
        if (whiteboardSnapshotKey != null && whiteboardSnapshotKey.isBlank()) {
            whiteboardSnapshotKey = null;
        }
        Long styleTemplateId = root.has("styleTemplateId") && root.get("styleTemplateId").isIntegralNumber()
                ? root.get("styleTemplateId").asLong()
                : null;

        Set<String> allKeys = new LinkedHashSet<>(attachmentKeys);
        if (whiteboardSnapshotKey != null) {
            allKeys.add(whiteboardSnapshotKey);
        }
        List<SessionAttachment> resolvedAttachments = allKeys.isEmpty()
                ? List.of()
                : attachmentRepository.findBySessionIdAndAttachmentKeyIn(session.getId(), allKeys);
        if (resolvedAttachments.size() != allKeys.size()) {
            throw new InvalidWsPayloadException("One or more attachmentKeys do not exist in this session");
        }

        List<MessageAttachmentRef> attachmentRefs = resolvedAttachments.stream()
                .map(a -> new MessageAttachmentRef(a.getAttachmentKey(), a.getSourceType().name(), a.getFileUrl()))
                .toList();

        SessionMessage persisted = transactionTemplate.execute(tx -> {
            SessionMessage msg = new SessionMessage();
            msg.setSessionId(session.getId());
            msg.setSenderType(SenderType.USER);
            msg.setSenderUserId(userId);
            msg.setContent(content);
            msg.setMentionAi(shouldTriggerAi);
            msg.setAttachmentsJson(serializeAttachments(attachmentRefs));
            SessionMessage saved = messageRepository.save(msg);
            sessionRepository.touchActivity(session.getId(), Instant.now());
            return saved;
        });

        SessionMessageDto messageDto = new SessionMessageDto(
                persisted.getId(),
                persisted.getSessionId(),
                persisted.getSenderType(),
                persisted.getSenderUserId(),
                nickname,
                persisted.getContent(),
                persisted.isMentionAi(),
                attachmentRefs,
                List.of(),
                0,
                0,
                0,
                0,
                persisted.getCreatedAt()
        );

        Map<String, Object> createdPayload = new LinkedHashMap<>();
        createdPayload.put("type", "CHAT_MESSAGE_CREATED");
        createdPayload.put("clientMessageId", clientMessageId);
        createdPayload.put("message", messageDto);
        broadcast(registry.getAllSessions(session.getId()), createdPayload);

        if (!shouldTriggerAi) {
            return;
        }

        try {
            userCreditService.requireMinimumCredits(userId, 1);
        } catch (DomainException ex) {
            sendError(wsSession, ex.getCode(), ex.getMessage());
            return;
        }

        AgentRunTask task = new AgentRunTask(
                UUID.randomUUID().toString(),
                session.getId(),
                persisted.getId(),
                userId,
                nickname,
                attachmentKeys,
                whiteboardSnapshotKey,
                styleTemplateId
        );
        EnqueueResult enqueue = registry.enqueueAgentTask(session.getId(), task);
        if (!enqueue.accepted()) {
            sendError(wsSession, "QUEUE_FULL", "AI 当前排队任务已达上限（3 条），请稍候再 @AI");
            return;
        }

        broadcastQueueUpdate(session.getId(), enqueue.agentRunning(), enqueue.pendingQueueSize());
        if (enqueue.runImmediately()) {
            agentExecutor.submit(() -> drainAgentQueue(session.getId(), task));
        }
    }

    private void drainAgentQueue(Long sessionId, AgentRunTask initialTask) {
        AgentRunTask current = initialTask;
        while (current != null) {
            AgentRunTask runningTask = current;
            try {
                agentOrchestrator.execute(runningTask, new AgentRunCallbacks() {
                    @Override
                    public void onStarted(AgentRunTask t) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_RUN_STARTED");
                        payload.put("runId", t.runId());
                        payload.put("triggerMessageId", t.triggerMessageId());
                        payload.put("triggerUserId", t.triggerUserId());
                        payload.put("triggerNickname", t.triggerNickname());
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onToolStart(int stepIndex, String toolName, String label) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_TOOL_START");
                        payload.put("runId", runningTask.runId());
                        payload.put("stepIndex", stepIndex);
                        payload.put("toolName", toolName);
                        payload.put("label", label);
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onToolResult(ToolStepDto step) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_TOOL_RESULT");
                        payload.put("runId", runningTask.runId());
                        payload.put("stepIndex", step.stepIndex());
                        payload.put("toolName", step.toolName());
                        payload.put("status", step.status());
                        payload.put("summary", step.summary());
                        payload.put("durationMs", step.durationMs());
                        payload.put("artifactVersion", step.artifactVersion());
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onTextDelta(String delta) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_TEXT_DELTA");
                        payload.put("runId", runningTask.runId());
                        payload.put("delta", delta);
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onArtifactCreated(SessionArtifactDto artifact) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "ARTIFACT_CREATED");
                        payload.put("runId", runningTask.runId());
                        payload.put("artifact", artifact);
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onCreditsUpdated(Long targetUserId, int remainingCredits) {
                        List<WebSocketSession> userConns = registry.getUserSessions(sessionId, targetUserId);
                        if (!userConns.isEmpty()) {
                            broadcast(userConns, Map.of(
                                    "type", "CREDITS_UPDATED",
                                    "remainingCredits", remainingCredits
                            ));
                        }
                    }

                    @Override
                    public void onCompleted(SessionMessageDto assistantMessage) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_RUN_COMPLETED");
                        payload.put("runId", runningTask.runId());
                        payload.put("message", assistantMessage);
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }

                    @Override
                    public void onFailed(String code, String errorMessage) {
                        Map<String, Object> payload = new LinkedHashMap<>();
                        payload.put("type", "AGENT_RUN_FAILED");
                        payload.put("runId", runningTask.runId());
                        payload.put("code", code);
                        payload.put("message", errorMessage);
                        broadcast(registry.getAllSessions(sessionId), payload);
                    }
                });
            } catch (Exception ex) {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("type", "AGENT_RUN_FAILED");
                payload.put("runId", runningTask.runId());
                payload.put("code", "AI_SERVICE_ERROR");
                payload.put("message", "智能体执行异常：" + ex.getMessage());
                broadcast(registry.getAllSessions(sessionId), payload);
            }

            NextTaskResult next = registry.completeAndPollNext(sessionId);
            broadcastQueueUpdate(sessionId, next.agentRunning(), next.pendingQueueSize());
            current = next.nextTask();
        }
    }

    private void handleStrokeDraw(Long sessionId, Long userId, JsonNode root) {
        String clientStrokeId = root.path("clientStrokeId").asText(null);
        String tool = root.path("tool").asText("");
        String color = root.path("color").asText(null);
        Integer lineWidth = root.has("lineWidth") && root.get("lineWidth").isInt()
                ? root.get("lineWidth").asInt()
                : null;
        List<PointDto> points = parsePoints(root.path("points"));
        StrokeCommitResult result = registry.appendStroke(sessionId, userId, clientStrokeId, tool, color, lineWidth, points);

        touchSessionActivity(sessionId);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "WB_STROKE_COMMITTED");
        out.put("seq", result.stroke().seq());
        out.put("authorUserId", result.stroke().authorUserId());
        out.put("clientStrokeId", result.stroke().clientStrokeId());
        out.put("tool", result.stroke().tool());
        out.put("color", result.stroke().color());
        out.put("lineWidth", result.stroke().lineWidth());
        out.put("points", result.stroke().points());
        broadcast(result.sessions(), out);
    }

    private void handleStrokeUndo(Long sessionId, Long userId) {
        UndoResult undo = registry.undoStroke(sessionId, userId);
        if (undo != null) {
            touchSessionActivity(sessionId);
            broadcast(undo.sessions(), Map.of(
                    "type", "WB_STROKE_UNDONE",
                    "seq", undo.seq(),
                    "removedSeq", undo.removedSeq(),
                    "actorUserId", undo.actorUserId()
            ));
        }
    }

    private void handleCanvasClear(Long sessionId, Long userId) {
        ClearResult cleared = registry.clearCanvas(sessionId, userId);
        if (cleared != null) {
            touchSessionActivity(sessionId);
            broadcast(cleared.sessions(), Map.of(
                    "type", "WB_CANVAS_CLEARED",
                    "seq", cleared.seq(),
                    "actorUserId", cleared.actorUserId()
            ));
        }
    }

    private void handleSetBackground(Long sessionId, Long userId, JsonNode root) {
        String imageUrl = root.has("imageUrl") && !root.get("imageUrl").isNull()
                ? root.get("imageUrl").asText("").trim()
                : null;
        if (imageUrl != null && imageUrl.isBlank()) {
            imageUrl = null;
        }
        sessionService.updateWhiteboardBackground(sessionId, imageUrl);
        BackgroundUpdateResult updated = registry.setBackground(sessionId, userId, imageUrl);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("type", "WB_BACKGROUND_UPDATED");
        out.put("seq", updated.seq());
        out.put("backgroundUrl", updated.backgroundUrl());
        out.put("actorUserId", updated.actorUserId());
        broadcast(updated.sessions(), out);
    }

    private void sendStateSync(
            WebSocketSession wsSession,
            CreativeSession session,
            List<SessionRuntimeRegistry.ParticipantDto> participants,
            long wbSeq,
            String bgUrl,
            List<SessionRuntimeRegistry.StrokeRecord> strokes,
            boolean agentRunning,
            int pendingQueueSize) {
        Map<String, Object> wb = new LinkedHashMap<>();
        wb.put("seq", wbSeq);
        wb.put("backgroundUrl", bgUrl);
        wb.put("strokes", strokes);

        Map<String, Object> sync = new LinkedHashMap<>();
        sync.put("type", "SESSION_STATE_SYNC");
        sync.put("sessionId", session.getId());
        sync.put("collabEnabled", session.isCollabEnabled());
        sync.put("collabStatus", session.getCollabStatus().name());
        sync.put("roomCode", session.getRoomCode());
        sync.put("maxParticipants", session.getMaxParticipants());
        sync.put("participants", participants);
        sync.put("agentRunning", agentRunning);
        sync.put("pendingQueueSize", pendingQueueSize);
        sync.put("maxQueueSize", SessionRuntimeRegistry.MAX_PENDING_QUEUE_SIZE);
        sync.put("whiteboard", wb);
        sendPayload(wsSession, sync);
    }

    private void broadcastQueueUpdate(Long sessionId, boolean agentRunning, int pendingQueueSize) {
        broadcast(registry.getAllSessions(sessionId), Map.of(
                "type", "AGENT_QUEUE_UPDATED",
                "agentRunning", agentRunning,
                "pendingQueueSize", pendingQueueSize,
                "maxQueueSize", SessionRuntimeRegistry.MAX_PENDING_QUEUE_SIZE
        ));
    }

    private List<String> parseAttachmentKeys(JsonNode keysNode) {
        if (keysNode == null || keysNode.isMissingNode() || keysNode.isNull()) {
            return List.of();
        }
        if (!keysNode.isArray()) {
            throw new InvalidWsPayloadException("attachmentKeys must be an array");
        }
        List<String> keys = new ArrayList<>();
        for (JsonNode item : keysNode) {
            String key = item.asText("").trim();
            if (!key.isEmpty()) {
                keys.add(key);
            }
        }
        if (keys.size() > 4) {
            throw new InvalidWsPayloadException("At most 4 attachments may be attached per message");
        }
        return keys;
    }

    private List<PointDto> parsePoints(JsonNode pointsNode) {
        if (!pointsNode.isArray()) {
            throw new InvalidWsPayloadException("points must be an array");
        }
        List<PointDto> points = new ArrayList<>();
        for (JsonNode p : pointsNode) {
            if (!p.has("x") || !p.has("y") || !p.get("x").isNumber() || !p.get("y").isNumber()) {
                throw new InvalidWsPayloadException("Each point must have numeric x and y");
            }
            points.add(new PointDto(p.get("x").asDouble(), p.get("y").asDouble()));
        }
        return points;
    }

    private String serializeAttachments(List<MessageAttachmentRef> refs) {
        if (refs == null || refs.isEmpty()) {
            return null;
        }
        try {
            return objectMapper.writeValueAsString(refs);
        } catch (Exception ex) {
            return null;
        }
    }

    private void touchSessionActivity(Long sessionId) {
        transactionTemplate.executeWithoutResult(status ->
                sessionRepository.touchActivity(sessionId, Instant.now()));
    }

    private Long extractSessionId(URI uri) {
        String path = uri.getPath();
        if (path == null) return null;
        int lastSlash = path.lastIndexOf('/');
        String segment = lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
        try {
            return Long.parseLong(segment);
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private void sendError(WebSocketSession session, String code, String message) {
        sendPayload(session, Map.of("type", "ERROR", "code", code, "message", message));
    }

    private void broadcast(List<WebSocketSession> sessions, Object payload) {
        if (sessions == null || sessions.isEmpty()) {
            return;
        }
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            return;
        }
        TextMessage textMessage = new TextMessage(json);
        for (WebSocketSession ws : sessions) {
            sendText(ws, textMessage);
        }
    }

    private void sendPayload(WebSocketSession session, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            sendText(session, new TextMessage(json));
        } catch (IOException ignored) {
        }
    }

    private void sendText(WebSocketSession session, TextMessage message) {
        if (session == null || !session.isOpen()) {
            return;
        }
        synchronized (session) {
            if (session.isOpen()) {
                try {
                    session.sendMessage(message);
                } catch (IOException ignored) {
                }
            }
        }
    }

    private void closeQuietly(WebSocketSession session, int code, String reason) {
        try {
            if (session != null && session.isOpen()) {
                session.close(new CloseStatus(code, reason));
            }
        } catch (IOException ignored) {
        }
    }
}
