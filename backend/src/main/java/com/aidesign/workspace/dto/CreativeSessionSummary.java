package com.aidesign.workspace.dto;

import com.aidesign.workspace.CollabStatus;
import com.aidesign.workspace.CreativeSession;
import com.aidesign.workspace.SessionPreset;

import java.time.Instant;

public record CreativeSessionSummary(
        Long id,
        Long ownerUserId,
        String ownerNickname,
        String title,
        SessionPreset preset,
        boolean collabEnabled,
        String roomCode,
        int maxParticipants,
        CollabStatus collabStatus,
        int onlineCount,
        int artifactCount,
        String whiteboardBgUrl,
        Instant lastActivityAt,
        Instant createdAt
) {
    public static CreativeSessionSummary from(
            CreativeSession session,
            String ownerNickname,
            int onlineCount,
            int artifactCount) {
        return new CreativeSessionSummary(
                session.getId(),
                session.getOwnerUserId(),
                ownerNickname,
                session.getTitle(),
                session.getPreset(),
                session.isCollabEnabled(),
                session.getRoomCode(),
                session.getMaxParticipants(),
                session.getCollabStatus(),
                onlineCount,
                artifactCount,
                session.getWhiteboardBgUrl(),
                session.getLastActivityAt(),
                session.getCreatedAt()
        );
    }
}
