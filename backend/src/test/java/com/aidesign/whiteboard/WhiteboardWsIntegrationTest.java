package com.aidesign.whiteboard;

import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.whiteboard.dto.WhiteboardRoomDto;
import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class WhiteboardWsIntegrationTest extends IntegrationTestSupport {

    private final List<WebSocketSession> openSessions = new ArrayList<>();

    @AfterEach
    void closeSockets() throws Exception {
        for (WebSocketSession session : openSessions) {
            if (session.isOpen()) {
                session.close();
            }
        }
        openSessions.clear();
    }

    @Test
    void strokesBroadcastInOrderAndReconnectRestoresTheCanvas() throws Exception {
        User alice = createUser("ws_alice", 20);
        User bob = createUser("ws_bob", 20);
        String roomCode = createRoom(userToken(alice), 2);

        Client aliceClient = connect(roomCode, userToken(alice));
        JsonNode aliceSync = awaitMessage(aliceClient, "STATE_SYNC");
        assertThat(aliceSync.path("participants").size()).isEqualTo(1);

        Client bobClient = connect(roomCode, userToken(bob));
        JsonNode bobSync = awaitMessage(bobClient, "STATE_SYNC");
        assertThat(bobSync.path("participants").size()).isEqualTo(2);
        awaitMessage(aliceClient, "PARTICIPANT_JOINED");

        sendStroke(aliceClient, "#1E293B", 4);
        JsonNode aliceCommitted = awaitMessage(aliceClient, "STROKE_COMMITTED");
        JsonNode bobCommitted = awaitMessage(bobClient, "STROKE_COMMITTED");
        assertThat(aliceCommitted.path("seq").asLong()).isEqualTo(1);
        assertThat(bobCommitted.path("seq").asLong()).isEqualTo(1);
        assertThat(bobCommitted.path("authorUserId").asLong()).isEqualTo(alice.getId());
        assertThat(bobCommitted.path("points").size()).isEqualTo(2);

        sendStroke(aliceClient, "#FF5722", 6);
        awaitMessage(aliceClient, "STROKE_COMMITTED");
        awaitMessage(bobClient, "STROKE_COMMITTED");

        bobClient.session().close();
        awaitMessage(aliceClient, "PARTICIPANT_LEFT");

        Client reconnected = connect(roomCode, userToken(bob));
        JsonNode restored = awaitMessage(reconnected, "STATE_SYNC");
        assertThat(restored.path("seq").asLong()).isEqualTo(2);
        assertThat(restored.path("strokes").size()).isEqualTo(2);

        reconnected.session().sendMessage(new TextMessage("{\"type\":\"STROKE_UNDO\"}"));
        JsonNode undone = awaitMessage(reconnected, "STROKE_UNDONE");
        assertThat(undone.path("removedSeq").asLong()).isEqualTo(2);
    }

    @Test
    void thirdParticipantIsRejectedWhenRoomIsFull() throws Exception {
        User alice = createUser("ws_full_a", 20);
        User bob = createUser("ws_full_b", 20);
        User carol = createUser("ws_full_c", 20);
        String roomCode = createRoom(userToken(alice), 2);

        Client aliceClient = connect(roomCode, userToken(alice));
        awaitMessage(aliceClient, "STATE_SYNC");
        Client bobClient = connect(roomCode, userToken(bob));
        awaitMessage(bobClient, "STATE_SYNC");

        Client carolClient = connect(roomCode, userToken(carol));
        CloseStatus status = carolClient.handler().closeStatus.get(8, TimeUnit.SECONDS);

        assertThat(status.getCode()).isEqualTo(4009);
        assertThat(status.getReason()).contains("ROOM_FULL");
    }

    @Test
    void closedRoomRejectsNewConnections() throws Exception {
        User alice = createUser("ws_closed", 20);
        String token = userToken(alice);
        String roomCode = createRoom(token, 2);
        closeRoom(roomCode, token);

        Client client = connect(roomCode, token);
        CloseStatus status = client.handler().closeStatus.get(8, TimeUnit.SECONDS);

        assertThat(status.getCode()).isEqualTo(4004);
        assertThat(status.getReason()).contains("ROOM_CLOSED");
    }

    private String createRoom(String token, int maxParticipants) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<WhiteboardRoomDto> response = restTemplate.exchange(
                url("/api/whiteboard/rooms"),
                HttpMethod.POST,
                new HttpEntity<>(Map.of("maxParticipants", maxParticipants), headers),
                WhiteboardRoomDto.class);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        return response.getBody().roomCode();
    }

    private void closeRoom(String roomCode, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        ResponseEntity<Void> response = restTemplate.exchange(
                url("/api/whiteboard/rooms/" + roomCode + "/close"),
                HttpMethod.POST,
                new HttpEntity<>(headers),
                Void.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    }

    private Client connect(String roomCode, String token) throws Exception {
        RecordingHandler handler = new RecordingHandler();
        WebSocketSession session = new StandardWebSocketClient()
                .execute(handler, "ws://localhost:" + port + "/ws/whiteboard/" + roomCode + "?token=" + token)
                .get(10, TimeUnit.SECONDS);
        openSessions.add(session);
        return new Client(session, handler);
    }

    private void sendStroke(Client client, String color, int lineWidth) throws Exception {
        Map<String, Object> payload = Map.of(
                "type", "STROKE_DRAW",
                "clientStrokeId", "stroke-" + System.nanoTime(),
                "tool", "PEN",
                "color", color,
                "lineWidth", lineWidth,
                "points", List.of(Map.of("x", 10, "y", 20), Map.of("x", 30, "y", 40))
        );
        client.session().sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
    }

    private JsonNode awaitMessage(Client client, String type) throws Exception {
        long deadline = System.currentTimeMillis() + 8000L;
        while (System.currentTimeMillis() < deadline) {
            String raw = client.handler().messages.poll(100, TimeUnit.MILLISECONDS);
            if (raw == null) {
                continue;
            }
            JsonNode node = objectMapper.readTree(raw);
            if (type.equals(node.path("type").asText())) {
                return node;
            }
        }
        throw new AssertionError("Expected WebSocket message type " + type + " within timeout");
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private record Client(WebSocketSession session, RecordingHandler handler) {
    }

    private static final class RecordingHandler extends TextWebSocketHandler {

        private final BlockingQueue<String> messages = new LinkedBlockingQueue<>();
        private final CompletableFuture<CloseStatus> closeStatus = new CompletableFuture<>();

        @Override
        protected void handleTextMessage(WebSocketSession session, TextMessage message) {
            messages.add(message.getPayload());
        }

        @Override
        public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
            closeStatus.complete(status);
        }
    }
}
