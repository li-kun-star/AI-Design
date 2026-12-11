package com.aidesign.common.security;

public record AuthenticatedPrincipal(Long id, String username, String role) {

    public boolean isUser() {
        return "ROLE_USER".equals(role);
    }

    public boolean isAdmin() {
        return "ROLE_ADMIN".equals(role);
    }
}
