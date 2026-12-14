package com.aidesign.workspace;

import com.aidesign.common.exception.DomainException;
import com.aidesign.common.storage.StorageService;
import com.aidesign.common.storage.StorageService.StoredImage;
import com.aidesign.style.StyleTemplate;
import com.aidesign.style.StyleTemplateRepository;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.aidesign.work.ExportPreset;
import com.aidesign.work.FrameStyle;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkExportService;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkService;
import com.aidesign.work.WorkType;
import com.aidesign.work.dto.WorkDto;
import com.aidesign.workspace.dto.CreativeSessionDetail;
import com.aidesign.workspace.dto.CreativeSessionSummary;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionAttachmentDto;
import com.aidesign.workspace.dto.SessionMessageDto;
import com.aidesign.workspace.dto.SessionMessageDto.MessageAttachmentRef;
import com.aidesign.workspace.dto.ToolStepDto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
public class WorkspaceSessionService {

    private static final String ROOM_CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final TypeReference<List<MessageAttachmentRef>> ATTACHMENTS_TYPE = new TypeReference<>() {};
    private static final TypeReference<List<ToolStepDto>> TOOL_STEPS_TYPE = new TypeReference<>() {};

    private final CreativeSessionRepository sessionRepository;
    private final SessionAttachmentRepository attachmentRepository;
    private final SessionMessageRepository messageRepository;
    private final SessionArtifactRepository artifactRepository;
    private final UserRepository userRepository;
    private final StyleTemplateRepository styleTemplateRepository;
    private final WorkRepository workRepository;
    private final WorkService workService;
    private final WorkExportService workExportService;
    private final StorageService storageService;
    private final SessionRuntimeRegistry runtimeRegistry;
    private final ObjectMapper objectMapper;

    public WorkspaceSessionService(
            CreativeSessionRepository sessionRepository,
            SessionAttachmentRepository attachmentRepository,
            SessionMessageRepository messageRepository,
            SessionArtifactRepository artifactRepository,
            UserRepository userRepository,
            StyleTemplateRepository styleTemplateRepository,
            WorkRepository workRepository,
            WorkService workService,
            WorkExportService workExportService,
            StorageService storageService,
            SessionRuntimeRegistry runtimeRegistry,
            ObjectMapper objectMapper) {
        this.sessionRepository = sessionRepository;
        this.attachmentRepository = attachmentRepository;
        this.messageRepository = messageRepository;
        this.artifactRepository = artifactRepository;
        this.userRepository = userRepository;
        this.styleTemplateRepository = styleTemplateRepository;
        this.workRepository = workRepository;
        this.workService = workService;
        this.workExportService = workExportService;
        this.storageService = storageService;
        this.runtimeRegistry = runtimeRegistry;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<CreativeSessionSummary> listOwnedSessions(Long userId) {
        List<CreativeSession> sessions = sessionRepository.findByOwnerUserIdOrderByLastActivityAtDescIdDesc(userId);
        String ownerNickname = userRepository.findById(userId).map(User::getNickname).orElse("");
        return sessions.stream()
                .map(s -> CreativeSessionSummary.from(
                        s,
                        ownerNickname,
                        runtimeRegistry.getOnlineParticipantCount(s.getId()),
                        artifactRepository.countBySessionId(s.getId())
                ))
                .toList();
    }

    @Transactional
    public CreativeSessionSummary createSession(Long userId, String rawTitle, SessionPreset preset) {
        String title = (rawTitle == null || rawTitle.isBlank()) ? "未命名创意会话" : rawTitle.trim();
        if (title.length() > 100) {
            throw DomainException.badRequest("INVALID_TITLE", "Session title must not exceed 100 characters");
        }
        CreativeSession session = new CreativeSession();
        session.setOwnerUserId(userId);
        session.setTitle(title);
        session.setPreset(preset == null ? SessionPreset.GENERAL : preset);
        session.setCollabEnabled(false);
        session.setCollabStatus(CollabStatus.SOLO);
        session.setMaxParticipants(6);
        session.setNextArtifactVersion(1);
        session.setLastActivityAt(Instant.now());
        CreativeSession saved = sessionRepository.save(session);

        String ownerNickname = userRepository.findById(userId).map(User::getNickname).orElse("");
        return CreativeSessionSummary.from(saved, ownerNickname, 0, 0);
    }

    @Transactional(readOnly = true)
    public CreativeSessionDetail getSessionDetail(Long sessionId, Long requestingUserId) {
        CreativeSession session = requireAccessibleSession(sessionId, requestingUserId);
        return buildDetail(session);
    }

    @Transactional(readOnly = true)
    public CreativeSessionDetail joinByRoomCode(String rawRoomCode, Long requestingUserId) {
        String roomCode = rawRoomCode == null ? "" : rawRoomCode.trim().toUpperCase(Locale.ROOT);
        if (roomCode.isEmpty()) {
            throw DomainException.badRequest("INVALID_ROOM_CODE", "Room code is required");
        }
        CreativeSession session = sessionRepository.findByRoomCode(roomCode)
                .orElseThrow(() -> DomainException.notFound("ROOM_NOT_FOUND", "Collaboration room not found"));

        if (!session.isCollabEnabled() || session.getCollabStatus() != CollabStatus.ACTIVE) {
            throw DomainException.badRequest("ROOM_CLOSED", "Collaboration room is closed");
        }

        boolean alreadyOnline = runtimeRegistry.getParticipants(session.getId(), session.getOwnerUserId()).stream()
                .anyMatch(p -> p.userId().equals(requestingUserId));
        int onlineCount = runtimeRegistry.getOnlineParticipantCount(session.getId());
        if (!alreadyOnline && onlineCount >= session.getMaxParticipants()) {
            throw DomainException.conflict("ROOM_FULL", "Collaboration room is full");
        }

        return buildDetail(session);
    }

    @Transactional
    public CreativeSessionSummary updateSession(Long sessionId, Long ownerUserId, String rawTitle, SessionPreset preset) {
        CreativeSession session = requireOwnedSession(sessionId, ownerUserId);
        if (rawTitle != null) {
            String trimmed = rawTitle.trim();
            if (trimmed.isEmpty() || trimmed.length() > 100) {
                throw DomainException.badRequest("INVALID_TITLE", "Session title must be 1-100 characters");
            }
            session.setTitle(trimmed);
        }
        if (preset != null) {
            session.setPreset(preset);
        }
        session.setLastActivityAt(Instant.now());
        CreativeSession saved = sessionRepository.save(session);
        return toSummary(saved);
    }

    @Transactional
    public void deleteSession(Long sessionId, Long ownerUserId) {
        CreativeSession session = requireOwnedSession(sessionId, ownerUserId);
        sessionRepository.delete(session);
    }

    @Transactional
    public CreativeSessionSummary enableCollab(Long sessionId, Long ownerUserId, Integer requestedMaxParticipants) {
        CreativeSession session = requireOwnedSession(sessionId, ownerUserId);
        int maxParticipants = requestedMaxParticipants == null ? 6 : requestedMaxParticipants;
        if (maxParticipants < 2 || maxParticipants > 6) {
            throw DomainException.badRequest("INVALID_MAX_PARTICIPANTS", "maxParticipants must be between 2 and 6");
        }
        if (session.getRoomCode() == null || session.getRoomCode().isBlank()) {
            session.setRoomCode(generateUniqueRoomCode());
        }
        session.setMaxParticipants(maxParticipants);
        session.setCollabEnabled(true);
        session.setCollabStatus(CollabStatus.ACTIVE);
        session.setLastActivityAt(Instant.now());
        CreativeSession saved = sessionRepository.save(session);
        return toSummary(saved);
    }

    @Transactional
    public CreativeSessionSummary closeCollab(Long sessionId, Long ownerUserId) {
        CreativeSession session = requireOwnedSession(sessionId, ownerUserId);
        session.setCollabEnabled(false);
        session.setCollabStatus(CollabStatus.CLOSED);
        session.setLastActivityAt(Instant.now());
        CreativeSession saved = sessionRepository.save(session);
        return toSummary(saved);
    }

    @Transactional
    public SessionAttachmentDto uploadAttachment(
            Long sessionId,
            Long userId,
            MultipartFile file,
            AttachmentSourceType sourceType) {
        requireAccessibleSession(sessionId, userId);
        AttachmentSourceType effectiveType = sourceType == null ? AttachmentSourceType.UPLOAD : sourceType;
        if (effectiveType == AttachmentSourceType.ARTIFACT_REF) {
            throw DomainException.badRequest("INVALID_SOURCE_TYPE", "Use artifact reference endpoint for ARTIFACT_REF");
        }
        String category = effectiveType == AttachmentSourceType.WHITEBOARD_SNAPSHOT ? "whiteboard" : "attachments";
        StoredImage stored = storageService.storeUploadedImage(file, category);

        String prefix = effectiveType == AttachmentSourceType.WHITEBOARD_SNAPSHOT ? "wb_" : "img_";
        String attachmentKey = nextAttachmentKey(sessionId, prefix);

        SessionAttachment attachment = new SessionAttachment();
        attachment.setSessionId(sessionId);
        attachment.setAttachmentKey(attachmentKey);
        attachment.setSourceType(effectiveType);
        attachment.setFileUrl(stored.url());
        attachment.setMimeType(stored.mimeType());
        attachment.setUploadedByUserId(userId);
        SessionAttachment saved = attachmentRepository.save(attachment);
        sessionRepository.touchActivity(sessionId, Instant.now());

        return SessionAttachmentDto.from(saved);
    }

    @Transactional
    public SessionAttachmentDto registerArtifactReference(Long sessionId, Long artifactId, Long userId) {
        requireAccessibleSession(sessionId, userId);
        SessionArtifact artifact = artifactRepository.findByIdAndSessionId(artifactId, sessionId)
                .orElseThrow(() -> DomainException.notFound("ARTIFACT_NOT_FOUND", "Session artifact not found"));
        if (artifact.getArtifactType() != ArtifactType.IMAGE || artifact.getImageUrl() == null) {
            throw DomainException.badRequest("ARTIFACT_NOT_IMAGE", "Only image artifacts can be referenced");
        }

        String key = "art_v" + artifact.getVersionNo();
        return attachmentRepository.findBySessionIdAndAttachmentKey(sessionId, key)
                .map(SessionAttachmentDto::from)
                .orElseGet(() -> {
                    SessionAttachment att = new SessionAttachment();
                    att.setSessionId(sessionId);
                    att.setAttachmentKey(key);
                    att.setSourceType(AttachmentSourceType.ARTIFACT_REF);
                    att.setFileUrl(artifact.getImageUrl());
                    att.setMimeType("image/png");
                    att.setUploadedByUserId(userId);
                    return SessionAttachmentDto.from(attachmentRepository.save(att));
                });
    }

    @Transactional
    public WorkDto saveWhiteboardSnapshotToWork(Long sessionId, Long userId, MultipartFile file, String rawTitle) {
        requireAccessibleSession(sessionId, userId);
        String title = rawTitle == null ? "" : rawTitle.trim();
        if (title.isEmpty() || title.length() > 100) {
            throw DomainException.badRequest("INVALID_TITLE", "Title must be 1-100 characters");
        }
        StoredImage stored = storageService.storeUploadedImage(file, "whiteboard");
        Work work = new Work();
        work.setUserId(userId);
        work.setWorkType(WorkType.WHITEBOARD_IMAGE);
        work.setTitle(title);
        work.setImageUrl(stored.url());
        work.setReviewStatus(ReviewStatus.PRIVATE);
        Work saved = workRepository.save(work);
        return workService.toDto(saved);
    }

    @Transactional
    public SessionArtifactDto updateTextArtifact(
            Long sessionId,
            Long artifactId,
            Long userId,
            String rawTitle,
            String rawTextContent) {
        requireAccessibleSession(sessionId, userId);
        SessionArtifact artifact = artifactRepository.findByIdAndSessionId(artifactId, sessionId)
                .orElseThrow(() -> DomainException.notFound("ARTIFACT_NOT_FOUND", "Session artifact not found"));
        if (artifact.getArtifactType() != ArtifactType.TEXT) {
            throw DomainException.badRequest("ARTIFACT_NOT_TEXT", "Only text artifacts can be edited");
        }
        String text = rawTextContent == null ? "" : rawTextContent.trim();
        if (text.isEmpty() || text.length() > 5000) {
            throw DomainException.badRequest("INVALID_TEXT_CONTENT", "Text content must be 1-5000 characters");
        }
        if (rawTitle != null) {
            String title = rawTitle.trim();
            if (title.isEmpty() || title.length() > 100) {
                throw DomainException.badRequest("INVALID_TITLE", "Title must be 1-100 characters");
            }
            artifact.setTitle(title);
        }
        artifact.setTextContent(text);
        SessionArtifact saved = artifactRepository.save(artifact);
        String creatorNick = userRepository.findById(saved.getCreatedByUserId()).map(User::getNickname).orElse("");
        return SessionArtifactDto.from(saved, null, creatorNick);
    }

    @Transactional(readOnly = true)
    public byte[] exportArtifactImage(
            Long sessionId,
            Long artifactId,
            Long userId,
            ExportPreset preset,
            FrameStyle frameStyle) {
        requireAccessibleSession(sessionId, userId);
        SessionArtifact artifact = artifactRepository.findByIdAndSessionId(artifactId, sessionId)
                .orElseThrow(() -> DomainException.notFound("ARTIFACT_NOT_FOUND", "Session artifact not found"));
        if (artifact.getArtifactType() != ArtifactType.IMAGE || artifact.getImageUrl() == null) {
            throw DomainException.badRequest("EXPORT_NOT_SUPPORTED", "Only image artifacts can be exported");
        }
        return workExportService.exportImageByUrl(artifact.getImageUrl(), preset, frameStyle);
    }

    @Transactional
    public WorkDto saveArtifactToWork(
            Long sessionId,
            Long artifactId,
            Long userId,
            String rawTitle,
            String textContentOverride) {
        requireAccessibleSession(sessionId, userId);
        SessionArtifact artifact = artifactRepository.findByIdAndSessionId(artifactId, sessionId)
                .orElseThrow(() -> DomainException.notFound("ARTIFACT_NOT_FOUND", "Session artifact not found"));

        String title = rawTitle == null ? "" : rawTitle.trim();
        if (title.isEmpty() || title.length() > 100) {
            throw DomainException.badRequest("INVALID_TITLE", "Title must be 1-100 characters");
        }

        Work work = new Work();
        work.setUserId(userId);
        work.setTitle(title);
        work.setReviewStatus(ReviewStatus.PRIVATE);

        if (artifact.getArtifactType() == ArtifactType.IMAGE) {
            work.setWorkType(WorkType.STYLE_IMAGE);
            work.setImageUrl(artifact.getImageUrl());
            work.setSourceImageUrl(artifact.getSourceImageUrl());
            work.setStyleTemplateId(artifact.getStyleTemplateId());
        } else {
            String effectiveText = (textContentOverride != null && !textContentOverride.isBlank())
                    ? textContentOverride.trim()
                    : artifact.getTextContent();
            if (effectiveText == null || effectiveText.isBlank() || effectiveText.length() > 5000) {
                throw DomainException.badRequest("INVALID_TEXT_CONTENT", "Text content must be 1-5000 characters");
            }
            work.setWorkType(WorkType.CREATIVE_TEXT);
            work.setTextCategory(artifact.getTextCategory());
            work.setTextContent(effectiveText);
            work.setKeywords(artifact.getKeywords());
        }

        Work saved = workRepository.save(work);
        return workService.toDto(saved);
    }

    @Transactional
    public void updateWhiteboardBackground(Long sessionId, String imageUrl) {
        CreativeSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> DomainException.notFound("SESSION_NOT_FOUND", "Session not found"));
        if (imageUrl != null && !imageUrl.isBlank()) {
            String trimmed = imageUrl.trim();
            boolean valid = artifactRepository.existsBySessionIdAndImageUrl(sessionId, trimmed)
                    || attachmentRepository.existsBySessionIdAndFileUrl(sessionId, trimmed);
            if (!valid) {
                throw DomainException.badRequest("INVALID_BACKGROUND_URL", "Background image must belong to this session");
            }
            session.setWhiteboardBgUrl(trimmed);
        } else {
            session.setWhiteboardBgUrl(null);
        }
        session.setLastActivityAt(Instant.now());
        sessionRepository.save(session);
    }

    @Transactional(readOnly = true)
    public CreativeSession requireAccessibleSession(Long sessionId, Long userId) {
        CreativeSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> DomainException.notFound("SESSION_NOT_FOUND", "Creative session not found"));
        if (session.getOwnerUserId().equals(userId)) {
            return session;
        }
        if (session.isCollabEnabled() && session.getCollabStatus() == CollabStatus.ACTIVE) {
            return session;
        }
        throw DomainException.forbidden("FORBIDDEN", "You do not have access to this creative session");
    }

    @Transactional(readOnly = true)
    public CreativeSession requireOwnedSession(Long sessionId, Long userId) {
        CreativeSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> DomainException.notFound("SESSION_NOT_FOUND", "Creative session not found"));
        if (!session.getOwnerUserId().equals(userId)) {
            throw DomainException.forbidden("FORBIDDEN", "Only the session owner can perform this action");
        }
        return session;
    }

    private CreativeSessionSummary toSummary(CreativeSession session) {
        String ownerNickname = userRepository.findById(session.getOwnerUserId()).map(User::getNickname).orElse("");
        return CreativeSessionSummary.from(
                session,
                ownerNickname,
                runtimeRegistry.getOnlineParticipantCount(session.getId()),
                artifactRepository.countBySessionId(session.getId())
        );
    }

    private CreativeSessionDetail buildDetail(CreativeSession session) {
        List<SessionMessage> messages = messageRepository.findBySessionIdOrderByIdAsc(session.getId());
        List<SessionArtifact> artifacts = artifactRepository.findBySessionIdOrderByVersionNoDesc(session.getId());

        Set<Long> userIds = new HashSet<>();
        userIds.add(session.getOwnerUserId());
        for (SessionMessage m : messages) {
            if (m.getSenderUserId() != null) userIds.add(m.getSenderUserId());
        }
        for (SessionArtifact a : artifacts) {
            userIds.add(a.getCreatedByUserId());
        }

        Map<Long, String> nicknames = userRepository.findAllById(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getNickname));

        Set<Long> styleIds = artifacts.stream()
                .map(SessionArtifact::getStyleTemplateId)
                .filter(id -> id != null)
                .collect(Collectors.toSet());
        Map<Long, String> styleNames = styleIds.isEmpty()
                ? Map.of()
                : styleTemplateRepository.findAllById(styleIds).stream()
                        .collect(Collectors.toMap(StyleTemplate::getId, StyleTemplate::getName));

        List<SessionMessageDto> messageDtos = messages.stream()
                .map(m -> new SessionMessageDto(
                        m.getId(),
                        m.getSessionId(),
                        m.getSenderType(),
                        m.getSenderUserId(),
                        m.getSenderType() == SenderType.ASSISTANT
                                ? "AI 创意助手"
                                : (m.getSenderUserId() != null ? nicknames.getOrDefault(m.getSenderUserId(), "") : "系统"),
                        m.getContent(),
                        m.isMentionAi(),
                        parseAttachments(m.getAttachmentsJson()),
                        parseToolSteps(m.getToolStepsJson()),
                        m.getPromptTokens(),
                        m.getCompletionTokens(),
                        m.getTotalTokens(),
                        m.getCreditsCharged(),
                        m.getCreatedAt()
                ))
                .toList();

        List<SessionArtifactDto> artifactDtos = artifacts.stream()
                .map(a -> SessionArtifactDto.from(
                        a,
                        a.getStyleTemplateId() != null ? styleNames.get(a.getStyleTemplateId()) : null,
                        nicknames.getOrDefault(a.getCreatedByUserId(), "")
                ))
                .toList();

        CreativeSessionSummary summary = CreativeSessionSummary.from(
                session,
                nicknames.getOrDefault(session.getOwnerUserId(), ""),
                runtimeRegistry.getOnlineParticipantCount(session.getId()),
                artifacts.size()
        );
        return new CreativeSessionDetail(summary, messageDtos, artifactDtos);
    }

    private List<MessageAttachmentRef> parseAttachments(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, ATTACHMENTS_TYPE);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private List<ToolStepDto> parseToolSteps(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            return objectMapper.readValue(json, TOOL_STEPS_TYPE);
        } catch (Exception ex) {
            return List.of();
        }
    }

    private String nextAttachmentKey(Long sessionId, String prefix) {
        long base = attachmentRepository.countBySessionId(sessionId) + 1;
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = prefix + (base + attempt);
            if (attachmentRepository.findBySessionIdAndAttachmentKey(sessionId, candidate).isEmpty()) {
                return candidate;
            }
        }
        return prefix + System.currentTimeMillis();
    }

    private String generateUniqueRoomCode() {
        for (int attempt = 0; attempt < 15; attempt++) {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(ROOM_CODE_CHARS.charAt(RANDOM.nextInt(ROOM_CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (!sessionRepository.existsByRoomCode(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("Failed to generate unique room code");
    }
}
