package com.aidesign.whiteboard;

import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.JwtService;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserDailyActivityService;
import com.aidesign.user.UserRepository;
import com.aidesign.whiteboard.RoomRuntimeRegistry.ClearResult;
import com.aidesign.whiteboard.RoomRuntimeRegistry.InvalidWsPayloadException;
import com.aidesign.whiteboard.RoomRuntimeRegistry.JoinResult;
import com.aidesign.whiteboard.RoomRuntimeRegistry.LeaveResult;
import com.aidesign.whiteboard.RoomRuntimeRegistry.PointDto;
import com.aidesign.whiteboard.RoomRuntimeRegistry.StrokeCommitResult;
import com.aidesign.whiteboard.RoomRuntimeRegistry.UndoResult;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.List;
import java.util.Map;

@Component
public class WhiteboardWebSocketHandler extends TextWebSocketHandler {

    private static final String ATTR_ROOM_CODE = "roomCode";
    private static final String ATTR_USER_ID = "userId";

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final UserDailyActivityService dailyActivityService;
    private final WhiteboardRoomRepository roomRepository;
    private final RoomRuntimeRegistry registry;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;

    public WhiteboardWebSocketHandler(
            JwtService jwtService,
            UserRepository userRepository,
            UserDailyActivityService dailyActivityService,
            WhiteboardRoomRepository roomRepository,
            RoomRuntimeRegistry registry,
            ObjectMapper objectMapper,
            TransactionTemplate transactionTemplate) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.dailyActivityService = dailyActivityService;
        this.roomRepository = roomRepository;
        this.registry = registry;
        this.objectMapper = objectMapper;
        this.transactionTemplate = transactionTemplate;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        URI uri = session.getUri();
        if (uri == null) {
            closeQuietly(session, 4004, "ROOM_NOT_FOUND");
            return;
        }
        String roomCode = extractRoomCode(uri);
        String token = UriComponentsBuilder.fromUri(uri).build().getQueryParams().getFirst("token");
        if (token == null || token.isBlank()) {
            closeQuietly(session, 4001, "UNAUTHORIZED");
            return;
        }

        AuthenticatedPrincipal principal = jwtService.parseToken(token);
        if (principal == null || !principal.isUser()) {
            closeQuietly(session, 4001, "UNAUTHORIZED");
            return;
        }

        User user = userRepository.findById(principal.id()).orElse(null);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) {
            closeQuietly(session, 4001, "ACCOUNT_DISABLED");
            return;
        }

        WhiteboardRoom room = roomRepository.findByRoomCode(roomCode).orElse(null);
        if (room == null || room.getStatus() != WhiteboardRoomStatus.ACTIVE) {
            closeQuietly(session, 4004, "ROOM_CLOSED");
            return;
        }

        JoinResult join = registry.joinSession(roomCode, room.getMaxParticipants(), user.getId(), user.getNickname(), session);
        if (!join.accepted()) {
            closeQuietly(session, 4009, "ROOM_FULL");
            return;
        }

        session.getAttributes().put(ATTR_ROOM_CODE, roomCode);
        session.getAttributes().put(ATTR_USER_ID, user.getId());

        dailyActivityService.recordActivity(user.getId());
        touchRoomActivity(roomCode);

        Map<String, Object> stateSync = new LinkedHashMap<>();
        stateSync.put("type", "STATE_SYNC");
        stateSync.put("roomCode", roomCode);
        stateSync.put("seq", join.seq());
        stateSync.put("participants", join.participants());
        stateSync.put("strokes", join.strokes());
        sendPayload(session, stateSync);

        if (!join.peerSessions().isEmpty()) {
            Map<String, Object> joinedMsg = Map.of(
                    "type", "PARTICIPANT_JOINED",
                    "participants", join.participants()
            );
            broadcast(join.peerSessions(), joinedMsg);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String roomCode = (String) session.getAttributes().get(ATTR_ROOM_CODE);
        Long userId = (Long) session.getAttributes().get(ATTR_USER_ID);
        if (roomCode == null || userId == null) {
            return;
        }

        User user = userRepository.findById(userId).orElse(null);
        if (user == null || user.getStatus() != AccountStatus.ACTIVE) {
            closeQuietly(session, 4001, "ACCOUNT_DISABLED");
            return;
        }

        try {
            JsonNode root = objectMapper.readTree(message.getPayload());
            String type = root.path("type").asText("");
            switch (type) {
                case "STROKE_DRAW" -> {
                    String clientStrokeId = root.path("clientStrokeId").asText(null);
                    String tool = root.path("tool").asText("");
                    String color = root.path("color").asText(null);
                    Integer lineWidth = root.has("lineWidth") && root.get("lineWidth").isInt()
                            ? root.get("lineWidth").asInt() : null;
                    List<PointDto> points = parsePoints(root.path("points"));
                    StrokeCommitResult result = registry.appendStroke(
                            roomCode, userId, clientStrokeId, tool, color, lineWidth, points);

                    touchRoomActivity(roomCode);
                    Map<String, Object> out = new LinkedHashMap<>();
                    out.put("type", "STROKE_COMMITTED");
                    out.put("seq", result.stroke().seq());
                    out.put("authorUserId", result.stroke().authorUserId());
                    out.put("clientStrokeId", result.stroke().clientStrokeId());
                    out.put("tool", result.stroke().tool());
                    out.put("color", result.stroke().color());
                    out.put("lineWidth", result.stroke().lineWidth());
                    out.put("points", result.stroke().points());
                    broadcast(result.sessions(), out);
                }
                case "STROKE_UNDO" -> {
                    UndoResult undo = registry.undoStroke(roomCode, userId);
                    if (undo != null) {
                        touchRoomActivity(roomCode);
                        broadcast(undo.sessions(), Map.of(
                                "type", "STROKE_UNDONE",
                                "seq", undo.seq(),
                                "removedSeq", undo.removedSeq(),
                                "actorUserId", undo.actorUserId()
                        ));
                    }
                }
                case "CANVAS_CLEAR" -> {
                    ClearResult cleared = registry.clearCanvas(roomCode, userId);
                    if (cleared != null) {
                        touchRoomActivity(roomCode);
                        broadcast(cleared.sessions(), Map.of(
                                "type", "CANVAS_CLEARED",
                                "seq", cleared.seq(),
                                "actorUserId", cleared.actorUserId()
                        ));
                    }
                }
                default -> sendError(session, "UNSUPPORTED_TYPE", "Unsupported message type: " + type);
            }
        } catch (InvalidWsPayloadException ex) {
            sendError(session, "INVALID_PAYLOAD", ex.getMessage());
        } catch (Exception ex) {
            sendError(session, "INVALID_PAYLOAD", "Malformed WebSocket message payload");
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String roomCode = (String) session.getAttributes().get(ATTR_ROOM_CODE);
        if (roomCode == null) {
            return;
        }
        LeaveResult left = registry.leaveSession(roomCode, session.getId());
        if (!left.remainingSessions().isEmpty()) {
            broadcast(left.remainingSessions(), Map.of(
                    "type", "PARTICIPANT_LEFT",
                    "participants", left.participants()
            ));
        }
    }

    public void notifyRoomClosed(String roomCode, String reason) {
        List<WebSocketSession> sessions = registry.removeRoom(roomCode);
        if (sessions.isEmpty()) {
            return;
        }
        Map<String, Object> msg = Map.of("type", "ROOM_CLOSED", "reason", reason);
        broadcast(sessions, msg);
        for (WebSocketSession s : sessions) {
            closeQuietly(s, 4004, reason);
        }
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

    private void touchRoomActivity(String roomCode) {
        transactionTemplate.executeWithoutResult(status ->
                roomRepository.touchActivity(roomCode, Instant.now()));
    }

    private String extractRoomCode(URI uri) {
        String path = uri.getPath();
        if (path == null) return "";
        int lastSlash = path.lastIndexOf('/');
        return lastSlash >= 0 ? path.substring(lastSlash + 1) : path;
    }

    private void sendError(WebSocketSession session, String code, String message) {
        sendPayload(session, Map.of("type", "ERROR", "code", code, "message", message));
    }

    private void broadcast(List<WebSocketSession> sessions, Object payload) {
        String json;
        try {
            json = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            return;
        }
        TextMessage textMessage = new TextMessage(json);
        for (WebSocketSession session : sessions) {
            sendText(session, textMessage);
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
        if (!session.isOpen()) {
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
            if (session.isOpen()) {
                session.close(new CloseStatus(code, reason));
            }
        } catch (IOException ignored) {
        }
    }
}
