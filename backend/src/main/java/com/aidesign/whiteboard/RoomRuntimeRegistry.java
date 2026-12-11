package com.aidesign.whiteboard;

import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.socket.WebSocketSession;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;
import java.util.regex.Pattern;

@Service
public class RoomRuntimeRegistry {

    private static final Pattern HEX_COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> ALLOWED_TOOLS = Set.of("PEN", "ERASER");

    private final ConcurrentHashMap<String, RoomRuntimeState> rooms = new ConcurrentHashMap<>();
    private final WhiteboardRoomRepository roomRepository;

    public RoomRuntimeRegistry(WhiteboardRoomRepository roomRepository, MeterRegistry meterRegistry) {
        this.roomRepository = roomRepository;
        Gauge.builder("ai_design_whiteboard_rooms_active", rooms, Map::size)
                .description("Current active in-memory collaborative whiteboard rooms")
                .register(meterRegistry);
        Gauge.builder("ai_design_whiteboard_participants_active", this, RoomRuntimeRegistry::getTotalParticipantCount)
                .description("Current connected WebSocket participants across all rooms")
                .register(meterRegistry);
    }

    public int getTotalParticipantCount() {
        return rooms.values().stream()
                .mapToInt(RoomRuntimeState::participantCount)
                .sum();
    }

    public int getParticipantCount(String roomCode) {
        RoomRuntimeState state = rooms.get(roomCode);
        return state == null ? 0 : state.participantCount();
    }

    public JoinResult joinSession(
            String roomCode,
            int maxParticipants,
            Long userId,
            String nickname,
            WebSocketSession session) {
        RoomRuntimeState state = rooms.computeIfAbsent(roomCode, k -> new RoomRuntimeState(roomCode, maxParticipants));
        state.lock.lock();
        try {
            if (state.sessions.size() >= state.maxParticipants) {
                return JoinResult.full();
            }
            ParticipantSession ps = new ParticipantSession(session.getId(), userId, nickname, session);
            state.sessions.put(session.getId(), ps);

            List<ParticipantInfo> participants = state.snapshotParticipants();
            List<StrokeRecord> strokes = List.copyOf(state.strokes);
            List<WebSocketSession> peers = state.otherWebSocketSessions(session.getId());
            return JoinResult.accepted(state.seq, participants, strokes, peers);
        } finally {
            state.lock.unlock();
        }
    }

    public LeaveResult leaveSession(String roomCode, String sessionId) {
        RoomRuntimeState state = rooms.get(roomCode);
        if (state == null) {
            return new LeaveResult(List.of(), List.of());
        }
        state.lock.lock();
        try {
            state.sessions.remove(sessionId);
            List<ParticipantInfo> participants = state.snapshotParticipants();
            List<WebSocketSession> remaining = state.allWebSocketSessions();
            return new LeaveResult(participants, remaining);
        } finally {
            state.lock.unlock();
        }
    }

    public StrokeCommitResult appendStroke(
            String roomCode,
            Long userId,
            String clientStrokeId,
            String tool,
            String color,
            Integer lineWidth,
            List<PointDto> points) {
        if (tool == null || !ALLOWED_TOOLS.contains(tool)) {
            throw new InvalidWsPayloadException("Tool must be PEN or ERASER");
        }
        if ("PEN".equals(tool) && (color == null || !HEX_COLOR.matcher(color).matches())) {
            throw new InvalidWsPayloadException("PEN color must be #RRGGBB");
        }
        if (lineWidth == null || lineWidth < 1 || lineWidth > 40) {
            throw new InvalidWsPayloadException("lineWidth must be between 1 and 40");
        }
        if (points == null || points.isEmpty() || points.size() > 2000) {
            throw new InvalidWsPayloadException("Stroke points must contain between 1 and 2000 coordinates");
        }

        RoomRuntimeState state = rooms.get(roomCode);
        if (state == null) {
            throw new InvalidWsPayloadException("Room is no longer active");
        }

        state.lock.lock();
        try {
            long nextSeq = ++state.seq;
            String normalizedColor = "ERASER".equals(tool) ? "#FFFFFF" : color;
            StrokeRecord record = new StrokeRecord(
                    nextSeq,
                    userId,
                    clientStrokeId,
                    tool,
                    normalizedColor,
                    lineWidth,
                    List.copyOf(points)
            );
            state.strokes.add(record);
            return new StrokeCommitResult(record, state.allWebSocketSessions());
        } finally {
            state.lock.unlock();
        }
    }

    public UndoResult undoStroke(String roomCode, Long actorUserId) {
        RoomRuntimeState state = rooms.get(roomCode);
        if (state == null) {
            return null;
        }
        state.lock.lock();
        try {
            if (state.strokes.isEmpty()) {
                return null;
            }
            int targetIdx = -1;
            for (int i = state.strokes.size() - 1; i >= 0; i--) {
                if (state.strokes.get(i).authorUserId().equals(actorUserId)) {
                    targetIdx = i;
                    break;
                }
            }
            if (targetIdx == -1) {
                targetIdx = state.strokes.size() - 1;
            }
            StrokeRecord removed = state.strokes.remove(targetIdx);
            long nextSeq = ++state.seq;
            return new UndoResult(nextSeq, removed.seq(), actorUserId, state.allWebSocketSessions());
        } finally {
            state.lock.unlock();
        }
    }

    public ClearResult clearCanvas(String roomCode, Long actorUserId) {
        RoomRuntimeState state = rooms.get(roomCode);
        if (state == null) {
            return null;
        }
        state.lock.lock();
        try {
            state.strokes.clear();
            long nextSeq = ++state.seq;
            return new ClearResult(nextSeq, actorUserId, state.allWebSocketSessions());
        } finally {
            state.lock.unlock();
        }
    }

    public List<WebSocketSession> removeRoom(String roomCode) {
        RoomRuntimeState state = rooms.remove(roomCode);
        if (state == null) {
            return List.of();
        }
        state.lock.lock();
        try {
            List<WebSocketSession> sessions = state.allWebSocketSessions();
            state.sessions.clear();
            state.strokes.clear();
            return sessions;
        } finally {
            state.lock.unlock();
        }
    }

    @Scheduled(fixedDelay = 60_000)
    @Transactional
    public void closeIdleRooms() {
        Instant cutoff = Instant.now().minus(30, ChronoUnit.MINUTES);
        List<WhiteboardRoom> staleCandidates = roomRepository
                .findByStatusAndLastActivityAtBefore(WhiteboardRoomStatus.ACTIVE, cutoff);
        Instant now = Instant.now();
        for (WhiteboardRoom room : staleCandidates) {
            if (getParticipantCount(room.getRoomCode()) == 0) {
                room.setStatus(WhiteboardRoomStatus.CLOSED);
                room.setClosedAt(now);
                roomRepository.save(room);
                rooms.remove(room.getRoomCode());
            }
        }
    }

    private static final class RoomRuntimeState {
        private final String roomCode;
        private final int maxParticipants;
        private final ReentrantLock lock = new ReentrantLock();
        private final Map<String, ParticipantSession> sessions = new LinkedHashMap<>();
        private final List<StrokeRecord> strokes = new ArrayList<>();
        private long seq = 0L;

        private RoomRuntimeState(String roomCode, int maxParticipants) {
            this.roomCode = roomCode;
            this.maxParticipants = maxParticipants;
        }

        private int participantCount() {
            lock.lock();
            try {
                return sessions.size();
            } finally {
                lock.unlock();
            }
        }

        private List<ParticipantInfo> snapshotParticipants() {
            return sessions.values().stream()
                    .map(s -> new ParticipantInfo(s.userId(), s.nickname()))
                    .toList();
        }

        private List<WebSocketSession> allWebSocketSessions() {
            return sessions.values().stream().map(ParticipantSession::session).toList();
        }

        private List<WebSocketSession> otherWebSocketSessions(String excludeSessionId) {
            return sessions.values().stream()
                    .filter(s -> !s.sessionId().equals(excludeSessionId))
                    .map(ParticipantSession::session)
                    .toList();
        }
    }

    private record ParticipantSession(String sessionId, Long userId, String nickname, WebSocketSession session) {
    }

    public record ParticipantInfo(Long userId, String nickname) {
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
            List<PointDto> points
    ) {
    }

    public record JoinResult(
            boolean accepted,
            long seq,
            List<ParticipantInfo> participants,
            List<StrokeRecord> strokes,
            List<WebSocketSession> peerSessions
    ) {
        static JoinResult full() {
            return new JoinResult(false, 0L, List.of(), List.of(), List.of());
        }

        static JoinResult accepted(long seq, List<ParticipantInfo> participants, List<StrokeRecord> strokes, List<WebSocketSession> peers) {
            return new JoinResult(true, seq, participants, strokes, peers);
        }
    }

    public record LeaveResult(List<ParticipantInfo> participants, List<WebSocketSession> remainingSessions) {
    }

    public record StrokeCommitResult(StrokeRecord stroke, List<WebSocketSession> sessions) {
    }

    public record UndoResult(long seq, long removedSeq, Long actorUserId, List<WebSocketSession> sessions) {
    }

    public record ClearResult(long seq, Long actorUserId, List<WebSocketSession> sessions) {
    }

    public static class InvalidWsPayloadException extends RuntimeException {
        public InvalidWsPayloadException(String message) {
            super(message);
        }
    }
}
