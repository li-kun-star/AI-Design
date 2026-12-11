package com.aidesign.work.dto;

import com.aidesign.work.ReviewStatus;
import com.aidesign.work.TextCategory;
import com.aidesign.work.Work;
import com.aidesign.work.WorkType;

import java.time.Instant;

public record WorkDto(
        Long id,
        Long userId,
        String authorNickname,
        WorkType workType,
        String title,
        String imageUrl,
        String textContent,
        String sourceImageUrl,
        Long styleTemplateId,
        String styleName,
        TextCategory textCategory,
        String keywords,
        ReviewStatus reviewStatus,
        String rejectReason,
        Integer likeCount,
        Integer commentCount,
        boolean likedByMe,
        Instant publishedAt,
        Instant createdAt
) {
    public static WorkDto from(Work work, String authorNickname, String styleName, boolean likedByMe) {
        return new WorkDto(
                work.getId(),
                work.getUserId(),
                authorNickname,
                work.getWorkType(),
                work.getTitle(),
                work.getImageUrl(),
                work.getTextContent(),
                work.getSourceImageUrl(),
                work.getStyleTemplateId(),
                styleName,
                work.getTextCategory(),
                work.getKeywords(),
                work.getReviewStatus(),
                work.getRejectReason(),
                work.getLikeCount(),
                work.getCommentCount(),
                likedByMe,
                work.getPublishedAt(),
                work.getCreatedAt()
        );
    }
}
