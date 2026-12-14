package com.aidesign.workspace;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface SessionMessageRepository extends JpaRepository<SessionMessage, Long> {

    List<SessionMessage> findBySessionIdOrderByIdAsc(Long sessionId);

    List<SessionMessage> findBySessionIdOrderByIdDesc(Long sessionId, Pageable pageable);
}
