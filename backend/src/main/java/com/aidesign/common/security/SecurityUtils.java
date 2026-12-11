package com.aidesign.common.security;

import com.aidesign.common.exception.DomainException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static AuthenticatedPrincipal requireUser() {
        AuthenticatedPrincipal principal = getPrincipal().orElseThrow(
                () -> DomainException.unauthorized("UNAUTHORIZED", "Authentication required"));
        if (!principal.isUser()) {
            throw DomainException.forbidden("FORBIDDEN", "Creator authentication required");
        }
        return principal;
    }

    public static AuthenticatedPrincipal requireAdmin() {
        AuthenticatedPrincipal principal = getPrincipal().orElseThrow(
                () -> DomainException.unauthorized("UNAUTHORIZED", "Admin authentication required"));
        if (!principal.isAdmin()) {
            throw DomainException.forbidden("FORBIDDEN", "Admin authentication required");
        }
        return principal;
    }

    public static Optional<AuthenticatedPrincipal> getPrincipal() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthenticatedPrincipal principal)) {
            return Optional.empty();
        }
        return Optional.of(principal);
    }
}
