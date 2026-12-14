package com.aidesign.workspace.agent;

import com.aidesign.workspace.dto.ToolStepDto;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.agentscope.core.hook.Hook;
import io.agentscope.core.hook.HookEvent;
import io.agentscope.core.hook.PostActingEvent;
import io.agentscope.core.hook.PostReasoningEvent;
import io.agentscope.core.hook.PreActingEvent;
import io.agentscope.core.message.ContentBlock;
import io.agentscope.core.message.TextBlock;
import io.agentscope.core.message.ToolResultBlock;
import io.agentscope.core.message.ToolUseBlock;
import io.agentscope.core.model.ChatUsage;
import reactor.core.publisher.Mono;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;

public class TokenUsageTrackingHook implements Hook {

    private final ObjectMapper objectMapper;
    private final Consumer<ToolStartNotice> onToolStart;
    private final Consumer<ToolStepDto> onToolResult;

    private final AtomicInteger stepCounter = new AtomicInteger(0);
    private final Map<String, PendingStep> pendingSteps = new ConcurrentHashMap<>();
    private final List<ToolStepDto> completedSteps = Collections.synchronizedList(new ArrayList<>());

    private final AtomicInteger hookPromptTokens = new AtomicInteger(0);
    private final AtomicInteger hookCompletionTokens = new AtomicInteger(0);
    private final AtomicInteger hookTotalTokens = new AtomicInteger(0);

    public TokenUsageTrackingHook(
            ObjectMapper objectMapper,
            Consumer<ToolStartNotice> onToolStart,
            Consumer<ToolStepDto> onToolResult) {
        this.objectMapper = objectMapper;
        this.onToolStart = onToolStart;
        this.onToolResult = onToolResult;
    }

    @Override
    public <T extends HookEvent> Mono<T> onEvent(T event) {
        if (event instanceof PreActingEvent pre) {
            ToolUseBlock toolUse = pre.getToolUse();
            if (toolUse != null) {
                int stepIndex = stepCounter.incrementAndGet();
                String key = toolUse.getId() != null ? toolUse.getId() : toolUse.getName() + "#" + stepIndex;
                pendingSteps.put(key, new PendingStep(stepIndex, toolUse.getName(), System.nanoTime()));
                onToolStart.accept(new ToolStartNotice(stepIndex, toolUse.getName(), labelForToolStart(toolUse.getName())));
            }
        } else if (event instanceof PostActingEvent post) {
            ToolUseBlock toolUse = post.getToolUse();
            ToolResultBlock toolResult = post.getToolResult();
            String toolName = toolUse != null ? toolUse.getName()
                    : (toolResult != null ? toolResult.getName() : "unknown_tool");
            String key = (toolUse != null && toolUse.getId() != null) ? toolUse.getId() : null;
            PendingStep pending = key != null ? pendingSteps.remove(key) : null;
            int stepIndex = pending != null ? pending.stepIndex() : stepCounter.incrementAndGet();
            int durationMs = pending != null
                    ? (int) Math.max(0L, (System.nanoTime() - pending.startNs()) / 1_000_000L)
                    : 0;

            ParsedToolOutcome outcome = parseOutcome(toolName, toolResult);
            ToolStepDto stepDto = new ToolStepDto(
                    stepIndex,
                    toolName,
                    outcome.status(),
                    outcome.summary(),
                    durationMs,
                    outcome.artifactVersion()
            );
            completedSteps.add(stepDto);
            onToolResult.accept(stepDto);
        } else if (event instanceof PostReasoningEvent postReasoning) {
            if (postReasoning.getReasoningMessage() != null && postReasoning.getReasoningMessage().getChatUsage() != null) {
                ChatUsage usage = postReasoning.getReasoningMessage().getChatUsage();
                recordUsage(usage);
            }
        }
        return Mono.just(event);
    }

    public void recordUsage(ChatUsage usage) {
        if (usage == null) {
            return;
        }
        int input = Math.max(0, usage.getInputTokens());
        int output = Math.max(0, usage.getOutputTokens());
        int total = Math.max(0, usage.getTotalTokens() > 0 ? usage.getTotalTokens() : input + output);
        hookPromptTokens.addAndGet(input);
        hookCompletionTokens.addAndGet(output);
        hookTotalTokens.addAndGet(total);
    }

    public int getPromptTokens() {
        return hookPromptTokens.get();
    }

    public int getCompletionTokens() {
        return hookCompletionTokens.get();
    }

    public int getTotalTokens() {
        return hookTotalTokens.get();
    }

    public List<ToolStepDto> getCompletedSteps() {
        return List.copyOf(completedSteps);
    }

    private String labelForToolStart(String toolName) {
        return switch (toolName == null ? "" : toolName) {
            case "list_style_templates" -> "正在查询平台艺术风格模板...";
            case "generate_image" -> "正在调用生图模型生成新版本...";
            case "publish_copy_version" -> "正在生成并保存新版文案成品...";
            default -> "正在执行工具 " + toolName + "...";
        };
    }

    private ParsedToolOutcome parseOutcome(String toolName, ToolResultBlock resultBlock) {
        String rawText = extractResultText(resultBlock);
        try {
            JsonNode node = objectMapper.readTree(rawText);
            String status = node.path("status").asText("SUCCESS");
            if ("FAILED".equalsIgnoreCase(status)) {
                String err = node.path("error").asText("工具执行失败");
                return new ParsedToolOutcome("FAILED", err, null);
            }
            if ("generate_image".equals(toolName)) {
                int ver = node.path("artifactVersion").asInt(0);
                return new ParsedToolOutcome("SUCCESS", ver > 0 ? "已生成图片成品 v" + ver : "图片生成完成", ver > 0 ? ver : null);
            }
            if ("publish_copy_version".equals(toolName)) {
                int ver = node.path("artifactVersion").asInt(0);
                return new ParsedToolOutcome("SUCCESS", ver > 0 ? "已保存文案成品 v" + ver : "文案版本已保存", ver > 0 ? ver : null);
            }
            if ("list_style_templates".equals(toolName)) {
                int count = node.path("count").asInt(0);
                return new ParsedToolOutcome("SUCCESS", "已读取 " + count + " 个启用风格模板", null);
            }
            return new ParsedToolOutcome("SUCCESS", "执行完成", null);
        } catch (Exception ignored) {
            return new ParsedToolOutcome("SUCCESS", rawText.isBlank() ? "执行完成" : truncate(rawText, 80), null);
        }
    }

    private String extractResultText(ToolResultBlock block) {
        if (block == null || block.getOutput() == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (ContentBlock content : block.getOutput()) {
            if (content instanceof TextBlock tb && tb.getText() != null) {
                sb.append(tb.getText());
            }
        }
        return sb.toString().trim();
    }

    private String truncate(String text, int max) {
        return text.length() <= max ? text : text.substring(0, max) + "...";
    }

    private record PendingStep(int stepIndex, String toolName, long startNs) {
    }

    private record ParsedToolOutcome(String status, String summary, Integer artifactVersion) {
    }

    public record ToolStartNotice(int stepIndex, String toolName, String label) {
    }
}
