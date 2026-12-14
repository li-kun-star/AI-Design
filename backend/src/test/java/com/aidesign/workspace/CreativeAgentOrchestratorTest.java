package com.aidesign.workspace;

import com.aidesign.ai.AiCallLog;
import com.aidesign.ai.AiCallLogRepository;
import com.aidesign.ai.AiCallStatus;
import com.aidesign.ai.AiCapability;
import com.aidesign.ai.AiImageClient;
import com.aidesign.common.storage.StorageService;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.workspace.SessionRuntimeRegistry.AgentRunTask;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator.AgentRunCallbacks;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionMessageDto;
import com.aidesign.workspace.dto.ToolStepDto;
import io.agentscope.core.message.ImageBlock;
import io.agentscope.core.message.Msg;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import reactor.core.publisher.Flux;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class CreativeAgentOrchestratorTest extends IntegrationTestSupport {

    @MockBean
    private Model creativeChatModel;

    @MockBean
    private AiImageClient aiImageClient;

    @Autowired
    private CreativeAgentOrchestrator orchestrator;

    @Autowired
    private WorkspaceSessionService sessionService;

    @Autowired
    private SessionMessageRepository messageRepository;

    @Autowired
    private SessionAttachmentRepository attachmentRepository;

    @Autowired
    private SessionArtifactRepository artifactRepository;

    @Autowired
    private StorageService storageService;

    @Autowired
    private AiCallLogRepository aiCallLogRepository;

    @Test
    void reactAgentExecutesImageAndCopyToolsWithMultimodalWhiteboardContextAndTokenBilling() throws Exception {
        User user = createUser("agent_creator", 20);
        var session = sessionService.createSession(user.getId(), "图文共创", SessionPreset.GENERAL);

        // Store whiteboard snapshot attachment
        byte[] wbPng = tinyPng(Color.RED);
        String wbUrl = storageService.storeBytes(wbPng, "whiteboard", "png");
        SessionAttachment wbAtt = new SessionAttachment();
        wbAtt.setSessionId(session.id());
        wbAtt.setAttachmentKey("wb_1");
        wbAtt.setSourceType(AttachmentSourceType.WHITEBOARD_SNAPSHOT);
        wbAtt.setFileUrl(wbUrl);
        wbAtt.setMimeType("image/png");
        wbAtt.setUploadedByUserId(user.getId());
        attachmentRepository.save(wbAtt);

        SessionMessage triggerMsg = new SessionMessage();
        triggerMsg.setSessionId(session.id());
        triggerMsg.setSenderType(SenderType.USER);
        triggerMsg.setSenderUserId(user.getId());
        triggerMsg.setContent("请根据白板红圈草图生成一张霓虹海报，并写一段小红书配文");
        triggerMsg.setMentionAi(true);
        triggerMsg = messageRepository.save(triggerMsg);

        byte[] generatedPng = tinyPng(Color.BLUE);
        when(aiImageClient.generateImage(any(), any(), any(), any())).thenReturn(generatedPng);

        AtomicInteger modelStep = new AtomicInteger(0);
        AtomicBoolean sawImageBlock = new AtomicBoolean(false);
        when(creativeChatModel.getModelName()).thenReturn("deepseek-flash-mock");
        when(creativeChatModel.stream(any(), any(), any())).thenAnswer(inv -> {
            List<Msg> msgs = inv.getArgument(0);
            for (Msg m : msgs) {
                if (m.hasContentBlocks(ImageBlock.class)) {
                    sawImageBlock.set(true);
                }
            }
            int step = modelStep.incrementAndGet();
            if (step == 1) {
                ToolUseBlock genImg = new ToolUseBlock(
                        "call_img_1",
                        "generate_image",
                        Map.of(
                                "prompt", "cyberpunk neon night poster matching whiteboard sketch",
                                "referenceImageId", "wb_1",
                                "title", "霓虹海报"
                        )
                );
                ToolUseBlock pubCopy = new ToolUseBlock(
                        "call_copy_1",
                        "publish_copy_version",
                        Map.of(
                                "category", "COPYWRITING",
                                "title", "霓虹海报小红书文案",
                                "content", "霓虹夜色点亮城市灵感，快来一起共创吧！",
                                "keywords", "霓虹,海报"
                        )
                );
                return Flux.just(ChatResponse.builder()
                        .id("resp-1")
                        .content(List.of(genImg, pubCopy))
                        .usage(new ChatUsage(900, 200, 0.2))
                        .finishReason("tool_calls")
                        .build());
            }
            return Flux.just(
                    ChatResponse.builder()
                            .id("resp-2a")
                            .content(List.of(TextBlock.builder().text("已为你生成海报 v1 ").build()))
                            .build(),
                    ChatResponse.builder()
                            .id("resp-2b")
                            .content(List.of(TextBlock.builder().text("并沉淀配文 v2。").build()))
                            .usage(new ChatUsage(600, 100, 0.3))
                            .finishReason("stop")
                            .build()
            );
        });

        List<SessionArtifactDto> emittedArtifacts = new ArrayList<>();
        List<ToolStepDto> emittedSteps = new ArrayList<>();
        StringBuilder streamedDeltas = new StringBuilder();
        AtomicReference<SessionMessageDto> completedRef = new AtomicReference<>();

        AgentRunTask task = new AgentRunTask(
                "run-test-1",
                session.id(),
                triggerMsg.getId(),
                user.getId(),
                user.getNickname(),
                List.of(),
                "wb_1",
                null
        );

        orchestrator.execute(task, new AgentRunCallbacks() {
            @Override public void onStarted(AgentRunTask t) {}
            @Override public void onToolStart(int stepIndex, String toolName, String label) {}
            @Override public void onToolResult(ToolStepDto step) { emittedSteps.add(step); }
            @Override public void onTextDelta(String delta) { streamedDeltas.append(delta); }
            @Override public void onArtifactCreated(SessionArtifactDto artifact) { emittedArtifacts.add(artifact); }
            @Override public void onCreditsUpdated(Long userId, int remainingCredits) {}
            @Override public void onCompleted(SessionMessageDto assistantMessage) { completedRef.set(assistantMessage); }
            @Override public void onFailed(String code, String message) {
                throw new AssertionError("Unexpected failure: " + code + " - " + message);
            }
        });

        assertThat(sawImageBlock.get()).isTrue();
        assertThat(emittedArtifacts).hasSize(2);
        assertThat(emittedSteps).hasSize(2);
        assertThat(completedRef.get()).isNotNull();
        assertThat(completedRef.get().content()).contains("海报 v1").contains("配文 v2");
        assertThat(streamedDeltas.toString()).contains("海报 v1");

        // Total tokens = (900+200) + (600+100) = 1800 -> ceil(1800 / 1000) = 2 chat credits + 2 image credits = 4 total
        assertThat(completedRef.get().totalTokens()).isEqualTo(1800);
        assertThat(completedRef.get().creditsCharged()).isEqualTo(4);
        assertThat(userRepository.findById(user.getId()).orElseThrow().getCredits()).isEqualTo(16);

        // Verify persisted artifacts & linked source_message_id
        List<SessionArtifact> savedArtifacts = artifactRepository.findBySessionIdOrderByVersionNoDesc(session.id());
        assertThat(savedArtifacts).hasSize(2);
        assertThat(savedArtifacts).allSatisfy(a -> assertThat(a.getSourceMessageId()).isEqualTo(completedRef.get().id()));

        // Verify AI call audit logs recorded AGENT_CHAT (1800 tokens), IMAGE_GENERATION, COPYWRITING_DRAFT
        List<AiCallLog> logs = aiCallLogRepository.findAll();
        assertThat(logs).anyMatch(l -> l.getCapability() == AiCapability.AGENT_CHAT
                && l.getStatus() == AiCallStatus.SUCCESS
                && l.getTotalTokens() == 1800
                && l.getCreditsCharged() == 2);
        assertThat(logs).anyMatch(l -> l.getCapability() == AiCapability.IMAGE_GENERATION
                && l.getStatus() == AiCallStatus.SUCCESS
                && l.getCreditsCharged() == 2);
        assertThat(logs).anyMatch(l -> l.getCapability() == AiCapability.COPYWRITING_DRAFT
                && l.getStatus() == AiCallStatus.SUCCESS);
    }

    private byte[] tinyPng(Color color) throws IOException {
        BufferedImage img = new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 4; y++) {
            for (int x = 0; x < 4; x++) {
                img.setRGB(x, y, color.getRGB());
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(img, "png", out);
        return out.toByteArray();
    }
}
