package com.aidesign.workspace;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface SessionAttachmentRepository extends JpaRepository<SessionAttachment, Long> {

    Optional<SessionAttachment> findBySessionIdAndAttachmentKey(Long sessionId, String attachmentKey);

    List<SessionAttachment> findBySessionIdAndAttachmentKeyIn(Long sessionId, Collection<String> attachmentKeys);

    boolean existsBySessionIdAndFileUrl(Long sessionId, String fileUrl);

    long countBySessionId(Long sessionId);
}
