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
        recordSuccess(userId, null, capability, durationMs, creditsCharged, 0, 0, 0);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordSuccess(
            Long userId,
            Long sessionId,
            AiCapability capability,
            long durationMs,
            int creditsCharged,
            int promptTokens,
            int completionTokens,
            int totalTokens) {
        int boundedDuration = (int) Math.max(0L, durationMs);
        int safePrompt = Math.max(0, promptTokens);
        int safeCompletion = Math.max(0, completionTokens);
        int safeTotal = Math.max(0, totalTokens > 0 ? totalTokens : safePrompt + safeCompletion);

        AiCallLog log = new AiCallLog();
        log.setUserId(userId);
        log.setSessionId(sessionId);
        log.setCapability(capability);
        log.setStatus(AiCallStatus.SUCCESS);
        log.setDurationMs(boundedDuration);
        log.setErrorSummary(null);
        log.setCreditsCharged(Math.max(0, creditsCharged));
        log.setPromptTokens(safePrompt);
        log.setCompletionTokens(safeCompletion);
        log.setTotalTokens(safeTotal);
        aiCallLogRepository.save(log);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long userId, AiCapability capability, long durationMs, String errorSummary) {
        recordFailure(userId, null, capability, durationMs, errorSummary);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordFailure(Long userId, Long sessionId, AiCapability capability, long durationMs, String errorSummary) {
        int boundedDuration = (int) Math.max(0L, durationMs);
        String summary = errorSummary == null ? "AI invocation failed" : errorSummary;
        if (summary.length() > 255) {
            summary = summary.substring(0, 255);
        }

        AiCallLog log = new AiCallLog();
        log.setUserId(userId);
        log.setSessionId(sessionId);
        log.setCapability(capability);
        log.setStatus(AiCallStatus.FAILED);
        log.setDurationMs(boundedDuration);
        log.setErrorSummary(summary);
        log.setCreditsCharged(0);
        log.setPromptTokens(0);
        log.setCompletionTokens(0);
        log.setTotalTokens(0);
        aiCallLogRepository.save(log);
    }
}
