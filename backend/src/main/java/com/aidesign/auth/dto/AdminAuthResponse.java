package com.aidesign.auth.dto;

public record AdminAuthResponse(
        String token,
        String username
) {
}
