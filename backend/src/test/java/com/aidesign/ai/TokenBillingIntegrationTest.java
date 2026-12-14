package com.aidesign.ai;

import com.aidesign.common.exception.DomainException;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.workspace.SenderType;
import com.aidesign.workspace.SessionMessage;
import com.aidesign.workspace.SessionMessageRepository;
import com.aidesign.workspace.SessionPreset;
import com.aidesign.workspace.SessionRuntimeRegistry.AgentRunTask;
import com.aidesign.workspace.WorkspaceSessionService;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator;
import com.aidesign.workspace.agent.CreativeAgentOrchestrator.AgentRunCallbacks;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionMessageDto;
import com.aidesign.workspace.dto.ToolStepDto;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatResponse;
import io.agentscope.core.model.ChatUsage;
import io.agentscope.core.model.Model;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import reactor.core.publisher.Flux;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

class TokenBillingIntegrationTest extends IntegrationTestSupport {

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
    private AiCallLogRepository aiCallLogRepository;

    @Test
    void imageToolFailureRefundsImageCreditsAndMultiplayerChargesOnlyMentioningUser() {
        User owner = createUser("payer_owner", 20);
        User member = createUser("payer_member", 10);

        var session = sessionService.createSession(owner.getId(), "协作扣费验证", SessionPreset.IMAGE);
        sessionService.enableCollab(session.id(), owner.getId(), 4);

        SessionMessage memberMention = new SessionMessage();
        memberMention.setSessionId(session.id());
        memberMention.setSenderType(SenderType.USER);
        memberMention.setSenderUserId(member.getId());
        memberMention.setContent("@AI 帮我画一只机械猫");
        memberMention.setMentionAi(true);
        memberMention = messageRepository.save(memberMention);

        when(aiImageClient.generateImage(any(), any(), any(), any()))
                .thenThrow(DomainException.badGateway("AI_IMAGE_SERVICE_ERROR", "upstream timeout"));

        AtomicInteger step = new AtomicInteger(0);
        when(creativeChatModel.getModelName()).thenReturn("deepseek-flash-mock");
        when(creativeChatModel.stream(any(), any(), any())).thenAnswer(inv -> {
            if (step.incrementAndGet() == 1) {
                return Flux.just(ChatResponse.builder()
                        .id("r1")
                        .content(List.of(new ToolUseBlock("c1", "generate_image", Map.of("prompt", "mecha cat"))))
                        .usage(new ChatUsage(300, 100, 0.1))
                        .finishReason("tool_calls")
                        .build());
            }
            return Flux.just(ChatResponse.builder()
                    .id("r2")
                    .content(List.of(TextBlock.builder().text("生图服务暂时超时，已自动退还生图点数。").build()))
                    .usage(new ChatUsage(300, 100, 0.1))
                    .finishReason("stop")
                    .build());
        });

        AtomicReference<SessionMessageDto> completed = new AtomicReference<>();
        orchestrator.execute(
                new AgentRunTask("run-refund", session.id(), memberMention.getId(), member.getId(), member.getNickname(), List.of(), null, null),
                new AgentRunCallbacks() {
                    @Override public void onStarted(AgentRunTask task) {}
                    @Override public void onToolStart(int stepIndex, String toolName, String label) {}
                    @Override public void onToolResult(ToolStepDto s) {}
                    @Override public void onTextDelta(String delta) {}
                    @Override public void onArtifactCreated(SessionArtifactDto artifact) {}
                    @Override public void onCreditsUpdated(Long userId, int remainingCredits) {}
                    @Override public void onCompleted(SessionMessageDto assistantMessage) { completed.set(assistantMessage); }
                    @Override public void onFailed(String code, String message) {
                        throw new AssertionError("Should finish gracefully with refund message: " + message);
                    }
                }
        );

        // Total tokens = 800 -> ceil(800 / 1000) = 1 credit charged ONLY to member; 2 image credits refunded!
        assertThat(completed.get()).isNotNull();
        assertThat(completed.get().creditsCharged()).isEqualTo(1);
        assertThat(userRepository.findById(owner.getId()).orElseThrow().getCredits()).isEqualTo(20);
        assertThat(userRepository.findById(member.getId()).orElseThrow().getCredits()).isEqualTo(9);

        assertThat(aiCallLogRepository.findAll()).anyMatch(l ->
                l.getCapability() == AiCapability.IMAGE_GENERATION
                        && l.getStatus() == AiCallStatus.FAILED
                        && l.getCreditsCharged() == 0
                        && l.getUserId().equals(member.getId()));
    }

    @Test
    void zeroCreditUserIsBlockedBeforeCallingModel() {
        User broke = createUser("broke_user", 0);
        var session = sessionService.createSession(broke.getId(), "无额度测试", SessionPreset.GENERAL);

        SessionMessage msg = new SessionMessage();
        msg.setSessionId(session.id());
        msg.setSenderType(SenderType.USER);
        msg.setSenderUserId(broke.getId());
        msg.setContent("你好");
        msg.setMentionAi(true);
        msg = messageRepository.save(msg);

        AtomicReference<String> errorCode = new AtomicReference<>();
        orchestrator.execute(
                new AgentRunTask("run-broke", session.id(), msg.getId(), broke.getId(), broke.getNickname(), List.of(), null, null),
                new AgentRunCallbacks() {
                    @Override public void onStarted(AgentRunTask task) { throw new AssertionError("Must not start"); }
                    @Override public void onToolStart(int stepIndex, String toolName, String label) {}
                    @Override public void onToolResult(ToolStepDto step) {}
                    @Override public void onTextDelta(String delta) {}
                    @Override public void onArtifactCreated(SessionArtifactDto artifact) {}
                    @Override public void onCreditsUpdated(Long userId, int remainingCredits) {}
                    @Override public void onCompleted(SessionMessageDto assistantMessage) {}
                    @Override public void onFailed(String code, String message) { errorCode.set(code); }
                }
        );

        assertThat(errorCode.get()).isEqualTo("INSUFFICIENT_CREDITS");
        assertThat(userRepository.findById(broke.getId()).orElseThrow().getCredits()).isEqualTo(0);
    }
}
