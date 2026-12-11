package com.aidesign.common.security;

import com.aidesign.auth.Admin;
import com.aidesign.auth.AdminRepository;
import com.aidesign.common.exception.ApiError;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserDailyActivityService;
import com.aidesign.user.UserRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final AdminRepository adminRepository;
    private final UserDailyActivityService dailyActivityService;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            UserRepository userRepository,
            AdminRepository adminRepository,
            UserDailyActivityService dailyActivityService,
            ObjectMapper objectMapper) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.adminRepository = adminRepository;
        this.dailyActivityService = dailyActivityService;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7).trim();
        AuthenticatedPrincipal principal = jwtService.parseToken(token);
        if (principal == null) {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "INVALID_TOKEN", "Invalid or expired token");
            return;
        }

        if (principal.isUser()) {
            User user = userRepository.findById(principal.id()).orElse(null);
            if (user == null) {
                writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "USER_NOT_FOUND", "User account does not exist");
                return;
            }
            if (user.getStatus() != AccountStatus.ACTIVE) {
                writeError(response, HttpServletResponse.SC_FORBIDDEN, "ACCOUNT_DISABLED", "Creator account is disabled");
                return;
            }
            dailyActivityService.recordActivity(user.getId());
        } else if (principal.isAdmin()) {
            Admin admin = adminRepository.findById(principal.id()).orElse(null);
            if (admin == null || admin.getStatus() != AccountStatus.ACTIVE) {
                writeError(response, HttpServletResponse.SC_FORBIDDEN, "ADMIN_DISABLED", "Admin account is unavailable");
                return;
            }
        } else {
            writeError(response, HttpServletResponse.SC_UNAUTHORIZED, "INVALID_ROLE", "Unsupported token role");
            return;
        }

        UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                principal,
                null,
                List.of(new SimpleGrantedAuthority(principal.role()))
        );
        SecurityContextHolder.getContext().setAuthentication(authentication);
        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletResponse response, int status, String code, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        objectMapper.writeValue(response.getWriter(), ApiError.of(code, message));
    }
}
