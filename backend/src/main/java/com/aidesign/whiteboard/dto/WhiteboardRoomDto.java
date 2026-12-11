package com.aidesign.whiteboard.dto;

import com.aidesign.whiteboard.WhiteboardRoom;
import com.aidesign.whiteboard.WhiteboardRoomStatus;

import java.time.Instant;

public record WhiteboardRoomDto(
        String roomCode,
        String inviteUrl,
        Integer maxParticipants,
        WhiteboardRoomStatus status,
        Integer participantCount,
        Instant createdAt
) {
    public static WhiteboardRoomDto from(WhiteboardRoom room, int participantCount) {
        return new WhiteboardRoomDto(
                room.getRoomCode(),
                "/whiteboard?room=" + room.getRoomCode(),
                room.getMaxParticipants(),
                room.getStatus(),
                participantCount,
                room.getCreatedAt()
        );
    }
}
