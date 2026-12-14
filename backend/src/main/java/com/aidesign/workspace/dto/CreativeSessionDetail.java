package com.aidesign.workspace.dto;

import java.util.List;

public record CreativeSessionDetail(
        CreativeSessionSummary session,
        List<SessionMessageDto> messages,
        List<SessionArtifactDto> artifacts
) {
}
