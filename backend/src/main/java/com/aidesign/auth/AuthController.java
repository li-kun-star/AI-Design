package com.aidesign.auth;

import com.aidesign.auth.dto.AuthRequest;
import com.aidesign.auth.dto.UserAuthResponse;
import com.aidesign.common.exception.DomainException;
import com.aidesign.common.security.JwtService;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserDailyActivityService;
import com.aidesign.user.UserRepository;
import com.aidesign.user.dto.UserProfile;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private static final int INITIAL_CREDITS = 20;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final UserDailyActivityService dailyActivityService;

    public AuthController(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            UserDailyActivityService dailyActivityService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dailyActivityService = dailyActivityService;
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    public UserAuthResponse register(@Valid @RequestBody AuthRequest request) {
        if (userRepository.existsByUsername(request.username())) {
            throw DomainException.conflict("USERNAME_EXISTS", "Username already exists");
        }

        User user = new User();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setNickname(request.username());
        user.setCredits(INITIAL_CREDITS);
        user.setStatus(AccountStatus.ACTIVE);
        User saved = userRepository.save(user);

        dailyActivityService.recordActivity(saved.getId());
        String token = jwtService.generateUserToken(saved.getId(), saved.getUsername());
        return new UserAuthResponse(token, UserProfile.from(saved));
    }

    @PostMapping("/login")
    @Transactional
    public UserAuthResponse login(@Valid @RequestBody AuthRequest request) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> DomainException.unauthorized("INVALID_CREDENTIALS", "Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw DomainException.unauthorized("INVALID_CREDENTIALS", "Invalid username or password");
        }
        if (user.getStatus() != AccountStatus.ACTIVE) {
            throw DomainException.forbidden("ACCOUNT_DISABLED", "Creator account is disabled");
        }

        dailyActivityService.recordActivity(user.getId());
        String token = jwtService.generateUserToken(user.getId(), user.getUsername());
        return new UserAuthResponse(token, UserProfile.from(user));
    }
}
