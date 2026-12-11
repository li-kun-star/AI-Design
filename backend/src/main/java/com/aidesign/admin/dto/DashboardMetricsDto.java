package com.aidesign.admin.dto;

import com.aidesign.ai.AiCapability;

import java.time.LocalDate;
import java.util.List;

public record DashboardMetricsDto(
        String range,
        long totalDau,
        long newWorksCount,
        long totalAiCalls,
        double aiSuccessRate,
        List<DailyTrendPoint> dailyTrend,
        List<CapabilityStat> capabilityStats
) {

    public record DailyTrendPoint(
            LocalDate date,
            long dau,
            long aiCalls,
            long aiSuccessCalls
    ) {
    }

    public record CapabilityStat(
            AiCapability capability,
            long totalCalls,
            long successCalls,
            long failedCalls,
            double successRate
    ) {
    }
}
