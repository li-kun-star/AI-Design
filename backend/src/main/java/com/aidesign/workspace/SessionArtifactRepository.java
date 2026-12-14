package com.aidesign.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface SessionArtifactRepository extends JpaRepository<SessionArtifact, Long> {

    List<SessionArtifact> findBySessionIdOrderByVersionNoDesc(Long sessionId);

    Optional<SessionArtifact> findByIdAndSessionId(Long id, Long sessionId);

    boolean existsBySessionIdAndImageUrl(Long sessionId, String imageUrl);

    int countBySessionId(Long sessionId);
}
