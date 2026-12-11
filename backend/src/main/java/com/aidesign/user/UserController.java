package com.aidesign.user;

import com.aidesign.common.exception.DomainException;
import com.aidesign.common.security.AuthenticatedPrincipal;
import com.aidesign.common.security.SecurityUtils;
import com.aidesign.user.dto.UserProfile;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserRepository userRepository;

    public UserController(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @GetMapping("/me")
    public UserProfile me() {
        AuthenticatedPrincipal principal = SecurityUtils.requireUser();
        User user = userRepository.findById(principal.id())
                .orElseThrow(() -> DomainException.notFound("USER_NOT_FOUND", "User not found"));
        return UserProfile.from(user);
    }
}
