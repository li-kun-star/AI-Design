package com.aidesign.workspace.dto;

import com.aidesign.workspace.SenderType;

import java.time.Instant;
import java.util.List;

public record SessionMessageDto(
        Long id,
        Long sessionId,
        SenderType senderType,
        Long senderUserId,
        String senderNickname,
        String content,
        boolean mentionAi,
        List<MessageAttachmentRef> attachments,
        List<ToolStepDto> toolSteps,
        int promptTokens,
        int completionTokens,
        int totalTokens,
        int creditsCharged,
        Instant createdAt
) {
    public record MessageAttachmentRef(
            String attachmentKey,
            String sourceType,
            String fileUrl
    ) {
    }
}
