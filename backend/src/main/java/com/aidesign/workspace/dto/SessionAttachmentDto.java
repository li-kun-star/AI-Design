package com.aidesign.workspace.dto;

import com.aidesign.workspace.AttachmentSourceType;
import com.aidesign.workspace.SessionAttachment;

import java.time.Instant;

public record SessionAttachmentDto(
        Long id,
        String attachmentKey,
        AttachmentSourceType sourceType,
        String fileUrl,
        String mimeType,
        Instant createdAt
) {
    public static SessionAttachmentDto from(SessionAttachment attachment) {
        return new SessionAttachmentDto(
                attachment.getId(),
                attachment.getAttachmentKey(),
                attachment.getSourceType(),
                attachment.getFileUrl(),
                attachment.getMimeType(),
                attachment.getCreatedAt()
        );
    }
}
