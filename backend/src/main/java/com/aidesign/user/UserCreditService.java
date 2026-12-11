package com.aidesign.user;

import com.aidesign.common.exception.DomainException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserCreditService {

    private final UserRepository userRepository;

    public UserCreditService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int deductCredits(Long userId, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Deduction amount must be positive");
        }
        int affected = userRepository.deductCreditsAtomically(userId, amount);
        if (affected == 0) {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> DomainException.notFound("USER_NOT_FOUND", "User not found"));
            if (user.getStatus() != AccountStatus.ACTIVE) {
                throw DomainException.forbidden("ACCOUNT_DISABLED", "Creator account is disabled");
            }
            throw DomainException.paymentRequired(
                    "Insufficient credits: required " + amount + ", available " + user.getCredits());
        }
        return getRemainingCredits(userId);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public int refundCredits(Long userId, int amount) {
        if (amount <= 0) {
            throw new IllegalArgumentException("Refund amount must be positive");
        }
        userRepository.addCreditsAtomically(userId, amount);
        return getRemainingCredits(userId);
    }

    @Transactional(readOnly = true)
    public int getRemainingCredits(Long userId) {
        return userRepository.findById(userId)
                .map(User::getCredits)
                .orElseThrow(() -> DomainException.notFound("USER_NOT_FOUND", "User not found"));
    }
}
