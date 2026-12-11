package com.aidesign.admin;

import com.aidesign.admin.dto.DashboardMetricsDto;
import com.aidesign.ai.AiCallLog;
import com.aidesign.ai.AiCallLogRepository;
import com.aidesign.ai.AiCallStatus;
import com.aidesign.ai.AiCapability;
import com.aidesign.common.exception.DomainException;
import com.aidesign.user.UserDailyActivityRepository;
import com.aidesign.work.WorkRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class DashboardMetricsService {

    private static final ZoneId ZONE = ZoneId.systemDefault();
    private static final Set<String> VALID_RANGES = Set.of("today", "7d", "30d");

    private final UserDailyActivityRepository userDailyActivityRepository;
    private final WorkRepository workRepository;
    private final AiCallLogRepository aiCallLogRepository;

    public DashboardMetricsService(
            UserDailyActivityRepository userDailyActivityRepository,
            WorkRepository workRepository,
            AiCallLogRepository aiCallLogRepository) {
        this.userDailyActivityRepository = userDailyActivityRepository;
        this.workRepository = workRepository;
        this.aiCallLogRepository = aiCallLogRepository;
    }

    @Transactional(readOnly = true)
    public DashboardMetricsDto compute(String range) {
        if (range == null || !VALID_RANGES.contains(range)) {
            throw DomainException.badRequest("INVALID_RANGE", "range must be one of today, 7d, 30d");
        }
        int days = switch (range) {
            case "today" -> 1;
            case "7d" -> 7;
            default -> 30;
        };

        LocalDate endDate = LocalDate.now(ZONE);
        LocalDate startDate = endDate.minusDays(days - 1L);
        Instant startAt = startDate.atStartOfDay(ZONE).toInstant();
        Instant endAt = endDate.plusDays(1).atStartOfDay(ZONE).toInstant();

        long totalDau = userDailyActivityRepository.countDistinctUsersInRange(startDate, endDate);
        long newWorksCount = workRepository.countByCreatedAtGreaterThanEqualAndCreatedAtLessThan(startAt, endAt);
        List<AiCallLog> aiCallLogs = aiCallLogRepository.findInRange(startAt, endAt);

        Map<LocalDate, Long> dauByDate = new HashMap<>();
        for (Object[] row : userDailyActivityRepository.countDailyDauInRange(startDate, endDate)) {
            dauByDate.put((LocalDate) row[0], ((Number) row[1]).longValue());
        }

        Map<LocalDate, long[]> callsByDate = new LinkedHashMap<>();
        for (LocalDate date = startDate; !date.isAfter(endDate); date = date.plusDays(1)) {
            callsByDate.put(date, new long[2]);
        }

        Map<AiCapability, long[]> callsByCapability = new EnumMap<>(AiCapability.class);
        for (AiCapability capability : AiCapability.values()) {
            callsByCapability.put(capability, new long[2]);
        }

        long successCalls = 0;
        for (AiCallLog log : aiCallLogs) {
            boolean success = log.getStatus() == AiCallStatus.SUCCESS;

            long[] dailyCounts = callsByDate.get(log.getCreatedAt().atZone(ZONE).toLocalDate());
            if (dailyCounts != null) {
                dailyCounts[0]++;
                if (success) {
                    dailyCounts[1]++;
                    successCalls++;
                }
            }

            long[] capabilityCounts = callsByCapability.get(log.getCapability());
            if (capabilityCounts != null) {
                capabilityCounts[0]++;
                if (success) {
                    capabilityCounts[1]++;
                }
            }
        }

        List<DashboardMetricsDto.DailyTrendPoint> dailyTrend = callsByDate.entrySet().stream()
                .map(entry -> new DashboardMetricsDto.DailyTrendPoint(
                        entry.getKey(),
                        dauByDate.getOrDefault(entry.getKey(), 0L),
                        entry.getValue()[0],
                        entry.getValue()[1]))
                .toList();

        List<DashboardMetricsDto.CapabilityStat> capabilityStats = callsByCapability.entrySet().stream()
                .map(entry -> new DashboardMetricsDto.CapabilityStat(
                        entry.getKey(),
                        entry.getValue()[0],
                        entry.getValue()[1],
                        entry.getValue()[0] - entry.getValue()[1],
                        successRate(entry.getValue()[1], entry.getValue()[0])))
                .toList();

        long totalCalls = aiCallLogs.size();
        return new DashboardMetricsDto(
                range,
                totalDau,
                newWorksCount,
                totalCalls,
                successRate(successCalls, totalCalls),
                dailyTrend,
                capabilityStats);
    }

    /**
     * Returns the success rate as a percentage rounded to two decimals (0-100).
     */
    private double successRate(long successCalls, long totalCalls) {
        if (totalCalls == 0) {
            return 0.0;
        }
        return Math.round(successCalls * 10000.0 / totalCalls) / 100.0;
    }
}
