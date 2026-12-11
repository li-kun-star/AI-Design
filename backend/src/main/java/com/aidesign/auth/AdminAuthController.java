package com.aidesign.auth;

import com.aidesign.auth.dto.AdminAuthResponse;
import com.aidesign.auth.dto.AdminProfile;
import com.aidesign.auth.dto.AuthRequest;
import com.aidesign.common.exception.DomainException;
import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.JwtService;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.user.AccountStatus;
import jakarta.validation.Valid;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/auth")
public class AdminAuthController {

    private final AdminRepository adminRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AdminAuthController(
            AdminRepository adminRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService) {
        this.adminRepository = adminRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    @PostMapping("/login")
    public AdminAuthResponse login(@Valid @RequestBody AuthRequest request) {
        Admin admin = adminRepository.findByUsername(request.username())
                .orElseThrow(() -> DomainException.unauthorized("INVALID_CREDENTIALS", "Invalid admin credentials"));

        if (!passwordEncoder.matches(request.password(), admin.getPasswordHash())) {
            throw DomainException.unauthorized("INVALID_CREDENTIALS", "Invalid admin credentials");
        }
        if (admin.getStatus() != AccountStatus.ACTIVE) {
            throw DomainException.forbidden("ADMIN_DISABLED", "Admin account is disabled");
        }

        String token = jwtService.generateAdminToken(admin.getId(), admin.getUsername());
        return new AdminAuthResponse(token, admin.getUsername());
    }

    @GetMapping("/me")
    public AdminProfile me() {
        AuthenticatedPrincipal principal = SecurityUtils.requireAdmin();
        Admin admin = adminRepository.findById(principal.id())
                .orElseThrow(() -> DomainException.unauthorized("ADMIN_NOT_FOUND", "Admin account not found"));
        if (admin.getStatus() != AccountStatus.ACTIVE) {
            throw DomainException.forbidden("ADMIN_DISABLED", "Admin account is disabled");
        }
        return new AdminProfile(admin.getId(), admin.getUsername());
    }
}
