package com.aidesign.ai;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AiCallLogRepository extends JpaRepository<AiCallLog, Long> {

    @Query("SELECT l FROM AiCallLog l WHERE l.createdAt >= :start AND l.createdAt < :end ORDER BY l.createdAt ASC")
    List<AiCallLog> findInRange(@Param("start") Instant start, @Param("end") Instant end);
}
