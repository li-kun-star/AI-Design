package com.aidesign.admin;

import com.aidesign.common.exception.DomainException;
import com.aidesign.user.AccountStatus;
import com.aidesign.user.User;
import com.aidesign.user.UserRepository;
import com.aidesign.user.dto.UserProfile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class AdminUserService {

    private final UserRepository userRepository;

    public AdminUserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public List<UserProfile> searchUsers(String keyword, AccountStatus status) {
        String normalizedKeyword = keyword == null || keyword.isBlank() ? null : keyword.trim();
        return userRepository.searchUsers(normalizedKeyword, status).stream()
                .map(UserProfile::from)
                .toList();
    }

    @Transactional
    public UserProfile updateStatus(Long userId, AccountStatus status) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> DomainException.notFound("USER_NOT_FOUND", "User not found"));
        user.setStatus(status);
        return UserProfile.from(userRepository.save(user));
    }
}
