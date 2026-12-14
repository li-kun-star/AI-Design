package com.aidesign.workspace;

import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.work.dto.ExportWorkRequest;
import com.aidesign.work.dto.WorkDto;
import com.aidesign.workspace.dto.CreativeSessionDetail;
import com.aidesign.workspace.dto.CreativeSessionSummary;
import com.aidesign.workspace.dto.SessionArtifactDto;
import com.aidesign.workspace.dto.SessionAttachmentDto;
import com.aidesign.workspace.dto.WorkspaceRequests.CreateSessionRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.EnableCollabRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.SaveArtifactToWorkRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.UpdateSessionRequest;
import com.aidesign.workspace.dto.WorkspaceRequests.UpdateTextArtifactRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/sessions")
public class WorkspaceController {

    private final WorkspaceSessionService sessionService;
    private final WorkspaceWebSocketHandler wsHandler;

    public WorkspaceController(
            WorkspaceSessionService sessionService,
            WorkspaceWebSocketHandler wsHandler) {
        this.sessionService = sessionService;
        this.wsHandler = wsHandler;
    }

    @GetMapping
    public List<CreativeSessionSummary> listSessions() {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.listOwnedSessions(user.id());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreativeSessionSummary createSession(@Valid @RequestBody(required = false) CreateSessionRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        String title = request != null ? request.title() : null;
        SessionPreset preset = request != null ? request.preset() : null;
        return sessionService.createSession(user.id(), title, preset);
    }

    @GetMapping("/join/{roomCode}")
    public CreativeSessionDetail joinByRoomCode(@PathVariable String roomCode) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.joinByRoomCode(roomCode, user.id());
    }

    @GetMapping("/{sessionId}")
    public CreativeSessionDetail getSession(@PathVariable Long sessionId) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.getSessionDetail(sessionId, user.id());
    }

    @PatchMapping("/{sessionId}")
    public CreativeSessionSummary updateSession(
            @PathVariable Long sessionId,
            @Valid @RequestBody UpdateSessionRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.updateSession(sessionId, user.id(), request.title(), request.preset());
    }

    @DeleteMapping("/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteSession(@PathVariable Long sessionId) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        sessionService.requireOwnedSession(sessionId, user.id());
        wsHandler.notifySessionDeleted(sessionId);
        sessionService.deleteSession(sessionId, user.id());
    }

    @PostMapping("/{sessionId}/collab/enable")
    public CreativeSessionSummary enableCollab(
            @PathVariable Long sessionId,
            @Valid @RequestBody(required = false) EnableCollabRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        Integer maxParticipants = request != null ? request.maxParticipants() : 6;
        CreativeSessionSummary summary = sessionService.enableCollab(sessionId, user.id(), maxParticipants);
        wsHandler.broadcastCollabStateSync(sessionId);
        return summary;
    }

    @PostMapping("/{sessionId}/collab/close")
    public CreativeSessionSummary closeCollab(@PathVariable Long sessionId) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        CreativeSessionSummary summary = sessionService.closeCollab(sessionId, user.id());
        wsHandler.notifyCollabClosed(sessionId, user.id());
        return summary;
    }

    @PostMapping(value = "/{sessionId}/attachments", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public SessionAttachmentDto uploadAttachment(
            @PathVariable Long sessionId,
            @RequestPart("image") MultipartFile image,
            @RequestParam(value = "sourceType", defaultValue = "UPLOAD") AttachmentSourceType sourceType) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.uploadAttachment(sessionId, user.id(), image, sourceType);
    }

    @PostMapping(value = "/{sessionId}/whiteboard/snapshot-work", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public WorkDto saveWhiteboardSnapshotToWork(
            @PathVariable Long sessionId,
            @RequestPart("image") MultipartFile image,
            @RequestParam("title") String title) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.saveWhiteboardSnapshotToWork(sessionId, user.id(), image, title);
    }

    @PatchMapping("/{sessionId}/artifacts/{artifactId}")
    public SessionArtifactDto updateTextArtifact(
            @PathVariable Long sessionId,
            @PathVariable Long artifactId,
            @Valid @RequestBody UpdateTextArtifactRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.updateTextArtifact(sessionId, artifactId, user.id(), request.title(), request.textContent());
    }

    @PostMapping(value = "/{sessionId}/artifacts/{artifactId}/export", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> exportArtifact(
            @PathVariable Long sessionId,
            @PathVariable Long artifactId,
            @Valid @RequestBody ExportWorkRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        byte[] png = sessionService.exportArtifactImage(sessionId, artifactId, user.id(), request.preset(), request.frameStyle());
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_PNG)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"artifact-" + artifactId + "-" + request.preset().name().toLowerCase() + ".png\"")
                .body(png);
    }

    @PostMapping("/{sessionId}/artifacts/{artifactId}/save-work")
    @ResponseStatus(HttpStatus.CREATED)
    public WorkDto saveArtifactToWork(
            @PathVariable Long sessionId,
            @PathVariable Long artifactId,
            @Valid @RequestBody SaveArtifactToWorkRequest request) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.saveArtifactToWork(sessionId, artifactId, user.id(), request.title(), request.textContent());
    }

    @PostMapping("/{sessionId}/artifacts/{artifactId}/reference")
    @ResponseStatus(HttpStatus.CREATED)
    public SessionAttachmentDto registerArtifactReference(
            @PathVariable Long sessionId,
            @PathVariable Long artifactId) {
        AuthenticatedPrincipal user = SecurityUtils.requireUser();
        return sessionService.registerArtifactReference(sessionId, artifactId, user.id());
    }
}
