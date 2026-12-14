package com.aidesign.workspace;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CreativeSessionRepository extends JpaRepository<CreativeSession, Long> {

    List<CreativeSession> findByOwnerUserIdOrderByLastActivityAtDescIdDesc(Long ownerUserId);

    Optional<CreativeSession> findByRoomCode(String roomCode);

    boolean existsByRoomCode(String roomCode);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM CreativeSession s WHERE s.id = :id")
    Optional<CreativeSession> findByIdForUpdate(@Param("id") Long id);

    @Modifying
    @Query("UPDATE CreativeSession s SET s.lastActivityAt = :now, s.updatedAt = :now WHERE s.id = :sessionId")
    int touchActivity(@Param("sessionId") Long sessionId, @Param("now") Instant now);
}
