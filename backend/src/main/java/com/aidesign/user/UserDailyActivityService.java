package com.aidesign.user;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;

@Service
public class UserDailyActivityService {

    private final UserDailyActivityRepository activityRepository;
    private final UserRepository userRepository;

    public UserDailyActivityService(
            UserDailyActivityRepository activityRepository,
            UserRepository userRepository) {
        this.activityRepository = activityRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public void recordActivity(Long userId) {
        activityRepository.recordActivityIgnore(LocalDate.now(), userId);
        userRepository.updateLastActiveAt(userId, Instant.now());
    }
}
