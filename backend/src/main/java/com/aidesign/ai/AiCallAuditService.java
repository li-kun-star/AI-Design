package com.aidesign.ai;

import com.aidesign.user.UserDailyActivityRepository;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDate;

@Service
public class AiCallAuditService {

    private final AiCallLogRepository aiCallLogRepository;
    private final MeterRegistry meterRegistry;

    public AiCallAuditService(
            AiCallLogRepository aiCallLogRepository,
            UserDailyActivityRepository userDailyActivityRepository,
            MeterRegistry meterRegistry) {
        this.aiCallLogRepository = aiCallLogRepository;
        this.meterRegistry = meterRegistry;

        Gauge.builder("ai_design_active_users_today", userDailyActivityRepository,
                        repo -> repo.countByActiveDate(LocalDate.now()))
                .description("Current day distinct active creator count")
                .register(meterRegistry);

        for (AiCapability capability : AiCapability.values()) {
            for (AiCallStatus status : AiCallStatus.values()) {
                Counter.builder("ai_design_ai_calls_total")
                        .tag("capability", capability.name())
                        .tag("status", status.name())
                        .description("Total AI capability invocations by outcome")
                        .register(meterRegistry);
                Timer.builder("ai_design_ai_call_duration_seconds")
                        .tag("capability", capability.name())
                        .tag("status", status.name())
                        .description("External AI invocation duration distribution")
                        .register(meterRegistry);
            }
            Counter.builder("ai_design_credits_consumed_total")
                    .tag("capability", capability.name())
                    .description("Net creator credits charged on successful AI calls")
                    .register(meterRegistry);
        }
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

        meterRegistry.counter("ai_design_ai_calls_total",
                        "capability", capability.name(),
                        "status", AiCallStatus.SUCCESS.name())
                .increment();
        meterRegistry.timer("ai_design_ai_call_duration_seconds",
                        "capability", capability.name(),
                        "status", AiCallStatus.SUCCESS.name())
                .record(Duration.ofMillis(boundedDuration));
        if (creditsCharged > 0) {
            meterRegistry.counter("ai_design_credits_consumed_total",
                            "capability", capability.name())
                    .increment(creditsCharged);
        }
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

        meterRegistry.counter("ai_design_ai_calls_total",
                        "capability", capability.name(),
                        "status", AiCallStatus.FAILED.name())
                .increment();
        meterRegistry.timer("ai_design_ai_call_duration_seconds",
                        "capability", capability.name(),
                        "status", AiCallStatus.FAILED.name())
                .record(Duration.ofMillis(boundedDuration));
    }
}
