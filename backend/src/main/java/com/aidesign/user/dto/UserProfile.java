package com.aidesign.user.dto;

import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;

import java.time.Instant;

public record UserProfile(
        Long id,
        String username,
        String nickname,
        String avatarUrl,
        Integer credits,
        AccountStatus status,
        Instant createdAt
) {
    public static UserProfile from(User user) {
        return new UserProfile(
                user.getId(),
                user.getUsername(),
                user.getNickname(),
                user.getAvatarUrl(),
                user.getCredits(),
                user.getStatus(),
                user.getCreatedAt()
        );
    }
}
