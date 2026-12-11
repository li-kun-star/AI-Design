package com.aidesign.auth.dto;

import com.aidesign.user.dto.UserProfile;

public record UserAuthResponse(
        String token,
        UserProfile user
) {
}
