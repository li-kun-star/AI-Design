package com.aidesign.workspace;

import org.springframework.stereotype.Component;
import org.springframework.web.socket.WebSocketSession;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
public class SessionRuntimeRegistry {

    public static final int MAX_PENDING_QUEUE_SIZE = 3;
    private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> VALID_TOOLS = Set.of("PEN", "ERASER");

    private final Map<Long, SessionRuntimeState> sessions = new ConcurrentHashMap<>();

    public JoinResult joinSession(
            Long sessionId,
            Long ownerUserId,
            boolean collabEnabled,
            int maxParticipants,
            String persistedBgUrl,
            Long userId,
            String nickname,
            WebSocketSession wsSession) {
        SessionRuntimeState state = sessions.computeIfAbsent(
                sessionId, id -> new SessionRuntimeState(id, persistedBgUrl));

        synchronized (state) {
            if (!state.backgroundInitialized) {
                state.backgroundUrl = persistedBgUrl;
                state.backgroundInitialized = true;
            }
            if (collabEnabled) {
                Set<Long> distinctUsers = state.connections.values().stream()
                        .map(ParticipantConnection::userId)
                        .collect(Collectors.toSet());
                if (!distinctUsers.contains(userId) && distinctUsers.size() >= maxParticipants) {
                    return new JoinResult(false, state.whiteboardSeq, state.backgroundUrl, List.of(), List.of(),
                            state.agentRunning, state.pendingQueue.size(), List.of());
                }
            }

            List<WebSocketSession> peers = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();

            state.connections.put(wsSession.getId(), new ParticipantConnection(wsSession.getId(), userId, nickname, wsSession));

            return new JoinResult(
                    true,
                    state.whiteboardSeq,
                    state.backgroundUrl,
                    snapshotParticipants(state, ownerUserId),
                    List.copyOf(state.strokes),
                    state.agentRunning,
                    state.pendingQueue.size(),
                    peers
            );
        }
    }

    public LeaveResult leaveSession(Long sessionId, Long ownerUserId, String wsSessionId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return new LeaveResult(List.of(), List.of());
        }
        synchronized (state) {
            state.connections.remove(wsSessionId);
            List<WebSocketSession> remaining = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            List<ParticipantDto> participants = snapshotParticipants(state, ownerUserId);
            if (state.connections.isEmpty() && !state.agentRunning && state.pendingQueue.isEmpty() && state.strokes.isEmpty()) {
                sessions.remove(sessionId, state);
            }
            return new LeaveResult(participants, remaining);
        }
    }

    public List<WebSocketSession> getAllSessions(Long sessionId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return List.of();
        }
        synchronized (state) {
            return state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
        }
    }

    public List<WebSocketSession> getUserSessions(Long sessionId, Long userId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return List.of();
        }
        synchronized (state) {
            return state.connections.values().stream()
                    .filter(c -> c.userId().equals(userId))
                    .map(ParticipantConnection::wsSession)
                    .toList();
        }
    }

    public int getOnlineParticipantCount(Long sessionId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return 0;
        }
        synchronized (state) {
            return (int) state.connections.values().stream()
                    .map(ParticipantConnection::userId)
                    .distinct()
                    .count();
        }
    }

    public List<ParticipantDto> getParticipants(Long sessionId, Long ownerUserId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return List.of();
        }
        synchronized (state) {
            return snapshotParticipants(state, ownerUserId);
        }
    }

    public CloseCollabResult disconnectNonOwners(Long sessionId, Long ownerUserId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return new CloseCollabResult(List.of(), List.of(), List.of());
        }
        synchronized (state) {
            List<WebSocketSession> removedPeers = new ArrayList<>();
            List<String> keysToRemove = new ArrayList<>();
            for (ParticipantConnection conn : state.connections.values()) {
                if (!conn.userId().equals(ownerUserId)) {
                    removedPeers.add(conn.wsSession());
                    keysToRemove.add(conn.wsSessionId());
                }
            }
            keysToRemove.forEach(state.connections::remove);
            List<WebSocketSession> ownerSessions = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            return new CloseCollabResult(removedPeers, ownerSessions, snapshotParticipants(state, ownerUserId));
        }
    }

    public List<WebSocketSession> removeSession(Long sessionId) {
        SessionRuntimeState state = sessions.remove(sessionId);
        if (state == null) {
            return List.of();
        }
        synchronized (state) {
            state.pendingQueue.clear();
            List<WebSocketSession> all = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            state.connections.clear();
            return all;
        }
    }

    // ==================== Agent FIFO Queue (Max 3 Pending) ====================

    public EnqueueResult enqueueAgentTask(Long sessionId, AgentRunTask task) {
        SessionRuntimeState state = sessions.computeIfAbsent(sessionId, id -> new SessionRuntimeState(id, null));
        synchronized (state) {
            if (!state.agentRunning) {
                state.agentRunning = true;
                return new EnqueueResult(true, true, true, state.pendingQueue.size());
            }
            if (state.pendingQueue.size() >= MAX_PENDING_QUEUE_SIZE) {
                return new EnqueueResult(false, false, true, state.pendingQueue.size());
            }
            state.pendingQueue.addLast(task);
            return new EnqueueResult(true, false, true, state.pendingQueue.size());
        }
    }

    public NextTaskResult completeAndPollNext(Long sessionId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return new NextTaskResult(null, false, 0);
        }
        synchronized (state) {
            AgentRunTask next = state.pendingQueue.pollFirst();
            if (next != null) {
                state.agentRunning = true;
                return new NextTaskResult(next, true, state.pendingQueue.size());
            }
            state.agentRunning = false;
            return new NextTaskResult(null, false, 0);
        }
    }

    public QueueSnapshot getQueueSnapshot(Long sessionId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return new QueueSnapshot(false, 0);
        }
        synchronized (state) {
            return new QueueSnapshot(state.agentRunning, state.pendingQueue.size());
        }
    }

    // ==================== Whiteboard Operations ====================

    public StrokeCommitResult appendStroke(
            Long sessionId,
            Long authorUserId,
            String clientStrokeId,
            String tool,
            String color,
            Integer lineWidth,
            List<PointDto> points) {
        if (tool == null || !VALID_TOOLS.contains(tool)) {
            throw new InvalidWsPayloadException("tool must be PEN or ERASER");
        }
        if ("PEN".equals(tool) && (color == null || !HEX_COLOR.matcher(color).matches())) {
            throw new InvalidWsPayloadException("PEN tool requires #RRGGBB color");
        }
        if (lineWidth == null || lineWidth < 1 || lineWidth > 40) {
            throw new InvalidWsPayloadException("lineWidth must be between 1 and 40");
        }
        if (points == null || points.isEmpty() || points.size() > 2000) {
            throw new InvalidWsPayloadException("points must contain between 1 and 2000 coordinates");
        }

        SessionRuntimeState state = sessions.computeIfAbsent(sessionId, id -> new SessionRuntimeState(id, null));
        synchronized (state) {
            long seq = ++state.whiteboardSeq;
            StrokeRecord stroke = new StrokeRecord(
                    seq,
                    authorUserId,
                    clientStrokeId,
                    tool,
                    "PEN".equals(tool) ? color : "#FFFFFF",
                    lineWidth,
                    List.copyOf(points)
            );
            state.strokes.add(stroke);
            List<WebSocketSession> targets = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            return new StrokeCommitResult(stroke, targets);
        }
    }

    public UndoResult undoStroke(Long sessionId, Long actorUserId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return null;
        }
        synchronized (state) {
            if (state.strokes.isEmpty()) {
                return null;
            }
            int removeIndex = -1;
            for (int i = state.strokes.size() - 1; i >= 0; i--) {
                if (state.strokes.get(i).authorUserId().equals(actorUserId)) {
                    removeIndex = i;
                    break;
                }
            }
            if (removeIndex < 0) {
                removeIndex = state.strokes.size() - 1;
            }
            StrokeRecord removed = state.strokes.remove(removeIndex);
            long seq = ++state.whiteboardSeq;
            List<WebSocketSession> targets = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            return new UndoResult(seq, removed.seq(), actorUserId, targets);
        }
    }

    public ClearResult clearCanvas(Long sessionId, Long actorUserId) {
        SessionRuntimeState state = sessions.get(sessionId);
        if (state == null) {
            return null;
        }
        synchronized (state) {
            state.strokes.clear();
            long seq = ++state.whiteboardSeq;
            List<WebSocketSession> targets = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            return new ClearResult(seq, actorUserId, targets);
        }
    }

    public BackgroundUpdateResult setBackground(Long sessionId, Long actorUserId, String backgroundUrl) {
        SessionRuntimeState state = sessions.computeIfAbsent(sessionId, id -> new SessionRuntimeState(id, backgroundUrl));
        synchronized (state) {
            state.backgroundUrl = backgroundUrl;
            state.backgroundInitialized = true;
            long seq = ++state.whiteboardSeq;
            List<WebSocketSession> targets = state.connections.values().stream()
                    .map(ParticipantConnection::wsSession)
                    .toList();
            return new BackgroundUpdateResult(seq, backgroundUrl, actorUserId, targets);
        }
    }

    private List<ParticipantDto> snapshotParticipants(SessionRuntimeState state, Long ownerUserId) {
        Map<Long, ParticipantDto> unique = new LinkedHashMap<>();
        for (ParticipantConnection conn : state.connections.values()) {
            unique.putIfAbsent(conn.userId(), new ParticipantDto(
                    conn.userId(),
                    conn.nickname(),
                    ownerUserId != null && ownerUserId.equals(conn.userId())
            ));
        }
        return new ArrayList<>(unique.values());
    }

    private static final class SessionRuntimeState {
        final Long sessionId;
        final Map<String, ParticipantConnection> connections = new LinkedHashMap<>();
        final List<StrokeRecord> strokes = new ArrayList<>();
        final Deque<AgentRunTask> pendingQueue = new ArrayDeque<>();
        long whiteboardSeq = 0L;
        String backgroundUrl;
        boolean backgroundInitialized;
        boolean agentRunning = false;

        SessionRuntimeState(Long sessionId, String backgroundUrl) {
            this.sessionId = sessionId;
            this.backgroundUrl = backgroundUrl;
            this.backgroundInitialized = backgroundUrl != null;
        }
    }

    private record ParticipantConnection(String wsSessionId, Long userId, String nickname, WebSocketSession wsSession) {
    }

    public record ParticipantDto(Long userId, String nickname, boolean isOwner) {
    }

    public record PointDto(double x, double y) {
    }

    public record StrokeRecord(
            long seq,
            Long authorUserId,
            String clientStrokeId,
            String tool,
            String color,
            int lineWidth,
            List<PointDto> points) {
    }

    public record AgentRunTask(
            String runId,
            Long sessionId,
            Long triggerMessageId,
            Long triggerUserId,
            String triggerNickname,
            List<String> attachmentKeys,
            String whiteboardSnapshotKey,
            Long styleTemplateId) {
    }

    public record JoinResult(
            boolean accepted,
            long whiteboardSeq,
            String backgroundUrl,
            List<ParticipantDto> participants,
            List<StrokeRecord> strokes,
            boolean agentRunning,
            int pendingQueueSize,
            List<WebSocketSession> peerSessions) {
    }

    public record LeaveResult(List<ParticipantDto> participants, List<WebSocketSession> remainingSessions) {
    }

    public record CloseCollabResult(
            List<WebSocketSession> disconnectedPeers,
            List<WebSocketSession> ownerSessions,
            List<ParticipantDto> remainingParticipants) {
    }

    public record EnqueueResult(boolean accepted, boolean runImmediately, boolean agentRunning, int pendingQueueSize) {
    }

    public record NextTaskResult(AgentRunTask nextTask, boolean agentRunning, int pendingQueueSize) {
    }

    public record QueueSnapshot(boolean agentRunning, int pendingQueueSize) {
    }

    public record StrokeCommitResult(StrokeRecord stroke, List<WebSocketSession> sessions) {
    }

    public record UndoResult(long seq, long removedSeq, Long actorUserId, List<WebSocketSession> sessions) {
    }

    public record ClearResult(long seq, Long actorUserId, List<WebSocketSession> sessions) {
    }

    public record BackgroundUpdateResult(long seq, String backgroundUrl, Long actorUserId, List<WebSocketSession> sessions) {
    }

    public static class InvalidWsPayloadException extends RuntimeException {
        public InvalidWsPayloadException(String message) {
            super(message);
        }
    }
}
