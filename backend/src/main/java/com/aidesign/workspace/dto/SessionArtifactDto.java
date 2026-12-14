package com.aidesign.workspace.dto;

import com.aidesign.work.TextCategory;
import com.aidesign.workspace.ArtifactType;
import com.aidesign.workspace.SessionArtifact;

import java.time.Instant;

public record SessionArtifactDto(
        Long id,
        Long sessionId,
        int versionNo,
        ArtifactType artifactType,
        String title,
        String imageUrl,
        String sourceImageUrl,
        Long styleTemplateId,
        String styleName,
        TextCategory textCategory,
        String textContent,
        String keywords,
        Long createdByUserId,
        String createdByNickname,
        Instant createdAt
) {
    public static SessionArtifactDto from(SessionArtifact artifact, String styleName, String createdByNickname) {
        return new SessionArtifactDto(
                artifact.getId(),
                artifact.getSessionId(),
                artifact.getVersionNo(),
                artifact.getArtifactType(),
                artifact.getTitle(),
                artifact.getImageUrl(),
                artifact.getSourceImageUrl(),
                artifact.getStyleTemplateId(),
                styleName,
                artifact.getTextCategory(),
                artifact.getTextContent(),
                artifact.getKeywords(),
                artifact.getCreatedByUserId(),
                createdByNickname,
                artifact.getCreatedAt()
        );
    }
}
