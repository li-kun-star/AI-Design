package com.aidesign.ai;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AiCallAuditService {

    private final AiCallLogRepository aiCallLogRepository;

    public AiCallAuditService(AiCallLogRepository aiCallLogRepository) {
        this.aiCallLogRepository = aiCallLogRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(Long userId, AiCapability capability, long durationMs, int creditsCharged) {
        int boundedDuration = (int) Math.max(0L, durationMs);

        AiCallLog log = new AiCallLog();
        log.setUserId(userId);
        log.setCapability(capability);
        log.setStatus(AiCallStatus.SUCCESS);
        log.setDurationMs(boundedDuration);
        log.setErrorSummary(null);
        log.setCreditsCharged(creditsCharged);
        aiCallLogRepository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long userId, AiCapability capability, long durationMs, String errorSummary) {
        int boundedDuration = (int) Math.max(0L, durationMs);
        String summary = errorSummary == null ? "AI invocation failed" : errorSummary;
        if (summary.length() > 255) {
            summary = summary.substring(0, 255);
        }

        AiCallLog log = new AiCallLog();
        log.setUserId(userId);
        log.setCapability(capability);
        log.setStatus(AiCallStatus.FAILED);
        log.setDurationMs(boundedDuration);
        log.setErrorSummary(summary);
        log.setCreditsCharged(0);
        aiCallLogRepository.save(log);
    }
}
