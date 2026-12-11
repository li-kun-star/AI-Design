package com.aidesign.whiteboard;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface WhiteboardRoomRepository extends JpaRepository<WhiteboardRoom, Long> {

    Optional<WhiteboardRoom> findByRoomCode(String roomCode);

    boolean existsByRoomCode(String roomCode);

    List<WhiteboardRoom> findByStatusAndLastActivityAtBefore(WhiteboardRoomStatus status, Instant cutoff);

    @Modifying
    @Query("UPDATE WhiteboardRoom r SET r.lastActivityAt = :now WHERE r.roomCode = :roomCode AND r.status = com.aidesign.whiteboard.WhiteboardRoomStatus.ACTIVE")
    int touchActivity(@Param("roomCode") String roomCode, @Param("now") Instant now);
}
