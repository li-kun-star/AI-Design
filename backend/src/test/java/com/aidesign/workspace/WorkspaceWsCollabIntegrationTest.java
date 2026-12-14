package com.aidesign.workspace;

import com.aidesign.common.storage.StorageService;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.fasterxml.jackson.databind.JsonNode;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.client.standard.StandardWebSocketClient;
import org.springframework.web.socket.handler.TextWebSocketHandler;
import reactor.core.publisher.Flux;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class WorkspaceWsCollabIntegrationTest extends IntegrationTestSupport {

    @MockBean
    private Model creativeChatModel;

    @Autowired
    private WorkspaceSessionService sessionService;

    @Autowired
    private SessionArtifactRepository artifactRepository;

    @Autowired
    private StorageService storageService;

    @Test
    void groupChatMentionGatingThreeItemFifoQueueAndWhiteboardSync() throws Exception {
        User owner = createUser("ws_alice", 20);
        User peer = createUser("ws_bob", 20);

        var session = sessionService.createSession(owner.getId(), "群聊协作测试", SessionPreset.GENERAL);
        sessionService.enableCollab(session.id(), owner.getId(), 4);

        // Seed a session artifact image so WB_SET_BACKGROUND validation passes
        String bgUrl = storageService.storeBytes(tinyPng(Color.ORANGE), "generated", "png");
        SessionArtifact art = new SessionArtifact();
        art.setSessionId(session.id());
        art.setVersionNo(1);
        art.setArtifactType(ArtifactType.IMAGE);
        art.setTitle("底图 v1");
        art.setImageUrl(bgUrl);
        art.setCreatedByUserId(owner.getId());
        artifactRepository.save(art);

        CountDownLatch releaseFirstAgentCall = new CountDownLatch(1);
        CountDownLatch firstAgentStarted = new CountDownLatch(1);

        when(creativeChatModel.getModelName()).thenReturn("deepseek-flash-mock");
        when(creativeChatModel.stream(any(), any(), any())).thenAnswer(inv -> {
            firstAgentStarted.countDown();
            return Flux.defer(() -> {
                try {
                    releaseFirstAgentCall.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                return Flux.just(ChatResponse.builder()
                        .id("r-ws")
                        .content(List.of(TextBlock.builder().text("收到指令，已完成回应。").build()))
                        .usage(new ChatUsage(200, 100, 0.1))
                        .finishReason("stop")
                        .build());
            });
        });

        BlockingQueue<JsonNode> aliceInbox = new LinkedBlockingQueue<>();
        BlockingQueue<JsonNode> bobInbox = new LinkedBlockingQueue<>();

        StandardWebSocketClient wsClient = new StandardWebSocketClient();
        WebSocketSession aliceWs = wsClient.execute(
                collectorHandler(aliceInbox),
                "ws://localhost:" + port + "/ws/sessions/" + session.id() + "?token=" + userToken(owner)
        ).get(5, TimeUnit.SECONDS);

        WebSocketSession bobWs = wsClient.execute(
                collectorHandler(bobInbox),
                "ws://localhost:" + port + "/ws/sessions/" + session.id() + "?token=" + userToken(peer)
        ).get(5, TimeUnit.SECONDS);

        try {
            JsonNode aliceSync = waitForType(aliceInbox, "SESSION_STATE_SYNC");
            assertThat(aliceSync.path("collabEnabled").asBoolean()).isTrue();
            JsonNode bobSync = waitForType(bobInbox, "SESSION_STATE_SYNC");
            assertThat(bobSync.path("participants").size()).isEqualTo(2);

            // 1. Plain group chat message (without @AI) broadcasts without invoking AI or charging credits
            bobWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "CHAT_SEND",
                    "content", "大家先讨论一下配色方案",
                    "mentionAi", false
            ))));
            JsonNode plainReceived = waitForType(aliceInbox, "CHAT_MESSAGE_CREATED");
            assertThat(plainReceived.path("message").path("content").asText()).isEqualTo("大家先讨论一下配色方案");
            assertThat(plainReceived.path("message").path("mentionAi").asBoolean()).isFalse();
            assertThat(userRepository.findById(peer.getId()).orElseThrow().getCredits()).isEqualTo(20);

            // 2. Whiteboard background & stroke sync between Alice and Bob
            aliceWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "WB_SET_BACKGROUND",
                    "imageUrl", bgUrl
            ))));
            JsonNode bgBroadcast = waitForType(bobInbox, "WB_BACKGROUND_UPDATED");
            assertThat(bgBroadcast.path("backgroundUrl").asText()).isEqualTo(bgUrl);

            bobWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "WB_STROKE_DRAW",
                    "tool", "PEN",
                    "color", "#EF4444",
                    "lineWidth", 4,
                    "points", List.of(Map.of("x", 10, "y", 20), Map.of("x", 50, "y", 60))
            ))));
            JsonNode strokeBroadcast = waitForType(aliceInbox, "WB_STROKE_COMMITTED");
            assertThat(strokeBroadcast.path("color").asText()).isEqualTo("#EF4444");

            // 3. Queue test: 1 running + 3 pending accepted; 4th pending rejected with QUEUE_FULL
            aliceWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "CHAT_SEND",
                    "content", "@AI 第一条执行中任务",
                    "mentionAi", true
            ))));
            assertThat(firstAgentStarted.await(5, TimeUnit.SECONDS)).isTrue();

            for (int i = 1; i <= 3; i++) {
                bobWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                        "type", "CHAT_SEND",
                        "content", "@AI 排队任务 " + i,
                        "mentionAi", true
                ))));
            }
            // Wait until queue reaches size 3
            waitForQueueSize(aliceInbox, 3);

            // 4th pending @AI must return QUEUE_FULL error to Bob
            bobWs.sendMessage(new TextMessage(objectMapper.writeValueAsString(Map.of(
                    "type", "CHAT_SEND",
                    "content", "@AI 超限的第 4 条排队任务",
                    "mentionAi", true
            ))));
            JsonNode queueErr = waitForType(bobInbox, "ERROR");
            assertThat(queueErr.path("code").asText()).isEqualTo("QUEUE_FULL");

            // Release agent and verify queue drains all 4 completed runs
            releaseFirstAgentCall.countDown();
            int completedCount = 0;
            long deadline = System.currentTimeMillis() + Duration.ofSeconds(10).toMillis();
            while (completedCount < 4 && System.currentTimeMillis() < deadline) {
                JsonNode msg = aliceInbox.poll(1, TimeUnit.SECONDS);
                if (msg != null && "AGENT_RUN_COMPLETED".equals(msg.path("type").asText())) {
                    completedCount++;
                }
            }
            assertThat(completedCount).isEqualTo(4);
        } finally {
            if (aliceWs.isOpen()) aliceWs.close();
            if (bobWs.isOpen()) bobWs.close();
        }
    }

    private TextWebSocketHandler collectorHandler(BlockingQueue<JsonNode> inbox) {
        return new TextWebSocketHandler() {
            @Override
            protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
                inbox.offer(objectMapper.readTree(message.getPayload()));
            }
        };
    }

    private JsonNode waitForType(BlockingQueue<JsonNode> inbox, String expectedType) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000L;
        while (System.currentTimeMillis() < deadline) {
            JsonNode msg = inbox.poll(250, TimeUnit.MILLISECONDS);
            if (msg != null && expectedType.equals(msg.path("type").asText())) {
                return msg;
            }
        }
        throw new AssertionError("Timed out waiting for WS message type: " + expectedType);
    }

    private void waitForQueueSize(BlockingQueue<JsonNode> inbox, int expectedSize) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000L;
        while (System.currentTimeMillis() < deadline) {
            JsonNode msg = inbox.poll(250, TimeUnit.MILLISECONDS);
            if (msg != null
                    && "AGENT_QUEUE_UPDATED".equals(msg.path("type").asText())
                    && msg.path("pendingQueueSize").asInt() == expectedSize) {
                return;
            }
        }
        throw new AssertionError("Timed out waiting for pendingQueueSize=" + expectedSize);
    }

    private byte[] tinyPng(Color color) throws IOException {
        BufferedImage img = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 8; y++) {
            for (int x = 0; x < 8; x++) {
                img.setRGB(x, y, color.getRGB());
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
