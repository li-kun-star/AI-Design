package com.aidesign.style.dto;

import com.aidesign.style.StyleStatus;
import com.aidesign.style.StyleTemplate;

import java.time.Instant;

public record StyleTemplateDto(
        Long id,
        String name,
        String coverImageUrl,
        String stylePrompt,
        Integer sortOrder,
        StyleStatus status,
        Instant updatedAt
) {
    public static StyleTemplateDto from(StyleTemplate entity) {
        return new StyleTemplateDto(
                entity.getId(),
                entity.getName(),
                entity.getCoverImageUrl(),
                entity.getStylePrompt(),
                entity.getSortOrder(),
                entity.getStatus(),
                entity.getUpdatedAt()
        );
    }
}
