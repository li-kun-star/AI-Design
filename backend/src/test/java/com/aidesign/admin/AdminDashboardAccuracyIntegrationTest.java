package com.aidesign.admin;

import com.aidesign.admin.dto.DashboardMetricsDto;
import com.aidesign.ai.AiCallLog;
import com.aidesign.ai.AiCallLogRepository;
import com.aidesign.ai.AiCallStatus;
import com.aidesign.ai.AiCapability;
import com.aidesign.common.exception.DomainException;
import com.aidesign.support.IntegrationTestSupport;
import com.aidesign.user.User;
import com.aidesign.work.ReviewStatus;
import com.aidesign.work.Work;
import com.aidesign.work.WorkRepository;
import com.aidesign.work.WorkType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AdminDashboardAccuracyIntegrationTest extends IntegrationTestSupport {

    private static final ZoneId ZONE = ZoneId.systemDefault();

    @Autowired
    private DashboardMetricsService dashboardMetricsService;

    @Autowired
    private AiCallLogRepository aiCallLogRepository;

    @Autowired
    private WorkRepository workRepository;

    @Test
    void todaysMetricsMatchAiCallLogsWithZeroDiscrepancy() {
        User user = createUser("dashboard_user", 20);
        jdbcTemplate.update("INSERT INTO user_daily_activity (active_date, user_id) VALUES (?, ?)",
                LocalDate.now(ZONE), user.getId());

        saveAiCall(user.getId(), AiCapability.AGENT_CHAT, AiCallStatus.SUCCESS, 1200, 2, 1500);
        saveAiCall(user.getId(), AiCapability.IMAGE_GENERATION, AiCallStatus.SUCCESS, 3800, 2, 0);
        saveAiCall(user.getId(), AiCapability.AGENT_CHAT, AiCallStatus.FAILED, 5000, 0, 0);
        saveWork(user.getId(), "作品一");
        saveWork(user.getId(), "作品二");

        DashboardMetricsDto metrics = dashboardMetricsService.compute("today");

        assertThat(metrics.range()).isEqualTo("today");
        assertThat(metrics.totalDau()).isEqualTo(1);
        assertThat(metrics.newWorksCount()).isEqualTo(2);
        assertThat(metrics.totalAiCalls()).isEqualTo(3);
        assertThat(metrics.aiSuccessRate()).isEqualTo(66.67);
        assertThat(metrics.totalTokens()).isEqualTo(1500);
        assertThat(metrics.dailyTrend()).hasSize(1);

        DashboardMetricsDto.DailyTrendPoint today = metrics.dailyTrend().get(0);
        assertThat(today.date()).isEqualTo(LocalDate.now(ZONE));
        assertThat(today.dau()).isEqualTo(1);
        assertThat(today.aiCalls()).isEqualTo(3);
        assertThat(today.aiSuccessCalls()).isEqualTo(2);
        assertThat(today.totalTokens()).isEqualTo(1500);

        Map<AiCapability, DashboardMetricsDto.CapabilityStat> stats = metrics.capabilityStats().stream()
                .collect(java.util.stream.Collectors.toMap(
                        DashboardMetricsDto.CapabilityStat::capability, stat -> stat));
        assertThat(stats.get(AiCapability.AGENT_CHAT).successRate()).isEqualTo(50.0);
        assertThat(stats.get(AiCapability.AGENT_CHAT).totalCalls()).isEqualTo(2);
        assertThat(stats.get(AiCapability.AGENT_CHAT).totalTokens()).isEqualTo(1500);
        assertThat(stats.get(AiCapability.IMAGE_GENERATION).successCalls()).isEqualTo(1);
        assertThat(stats.get(AiCapability.IMAGE_GENERATION).successRate()).isEqualTo(100.0);

        assertThatMetricsMatchTransactionalLogs(metrics);
    }

    @Test
    void sevenDayAndThirtyDayRangesAggregateCalendarWindowsExactly() {
        User user = createUser("dashboard_range", 20);
        saveAiCall(user.getId(), AiCapability.TEXT_CREATIVE, AiCallStatus.SUCCESS, 300, 1);

        DashboardMetricsDto sevenDays = dashboardMetricsService.compute("7d");
        assertThat(sevenDays.dailyTrend()).hasSize(7);
        assertThat(sevenDays.dailyTrend().get(6).date()).isEqualTo(LocalDate.now(ZONE));
        assertThat(sevenDays.totalAiCalls()).isEqualTo(1);

        DashboardMetricsDto thirtyDays = dashboardMetricsService.compute("30d");
        assertThat(thirtyDays.dailyTrend()).hasSize(30);
        assertThat(thirtyDays.capabilityStats()).hasSize(AiCapability.values().length);
        assertThat(thirtyDays.totalAiCalls()).isEqualTo(1);
        assertThatMetricsMatchTransactionalLogs(thirtyDays);
    }

    @Test
    void dashboardEndpointRequiresAdminRoleAndReturnsMetrics() {
        User user = createUser("dashboard_api", 20);
        saveAiCall(user.getId(), AiCapability.STYLE_TRANSFER, AiCallStatus.SUCCESS, 900, 2);

        HttpHeaders adminHeaders = new HttpHeaders();
        adminHeaders.setBearerAuth(adminToken());
        ResponseEntity<DashboardMetricsDto> adminResponse = restTemplate.exchange(
                url("/api/admin/dashboard/metrics?range=today"),
                HttpMethod.GET,
                new HttpEntity<>(adminHeaders),
                DashboardMetricsDto.class);

        assertThat(adminResponse.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(adminResponse.getBody()).isNotNull();
        assertThat(adminResponse.getBody().totalAiCalls()).isEqualTo(1);

        HttpHeaders userHeaders = new HttpHeaders();
        userHeaders.setBearerAuth(userToken(user));
        ResponseEntity<String> forbidden = restTemplate.exchange(
                url("/api/admin/dashboard/metrics?range=today"),
                HttpMethod.GET,
                new HttpEntity<>(userHeaders),
                String.class);

        assertThat(forbidden.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }

    @Test
    void unsupportedRangeIsRejected() {
        assertThatThrownBy(() -> dashboardMetricsService.compute("90d"))
                .isInstanceOf(DomainException.class)
                .hasMessageContaining("today, 7d, 30d");
    }

    private void saveAiCall(
            Long userId,
            AiCapability capability,
            AiCallStatus status,
            int durationMs,
            int creditsCharged) {
        saveAiCall(userId, capability, status, durationMs, creditsCharged, 0);
    }

    private void saveAiCall(
            Long userId,
            AiCapability capability,
            AiCallStatus status,
            int durationMs,
            int creditsCharged,
            int totalTokens) {
        AiCallLog log = new AiCallLog();
        log.setUserId(userId);
        log.setCapability(capability);
        log.setStatus(status);
        log.setDurationMs(durationMs);
        log.setErrorSummary(status == AiCallStatus.FAILED ? "simulated failure" : null);
        log.setCreditsCharged(creditsCharged);
        log.setTotalTokens(totalTokens);
        aiCallLogRepository.save(log);
    }

    private void saveWork(Long userId, String title) {
        Work work = new Work();
        work.setUserId(userId);
        work.setWorkType(WorkType.CREATIVE_TEXT);
        work.setTitle(title);
        work.setTextContent("content for " + title);
        work.setReviewStatus(ReviewStatus.PRIVATE);
        workRepository.save(work);
    }

    private void assertThatMetricsMatchTransactionalLogs(DashboardMetricsDto metrics) {
        LocalDate endDate = LocalDate.now(ZONE);
        LocalDate startDate = endDate.minusDays(metrics.dailyTrend().size() - 1L);
        Instant startAt = startDate.atStartOfDay(ZONE).toInstant();
        Instant endAt = endDate.plusDays(1).atStartOfDay(ZONE).toInstant();

        List<AiCallLog> logs = aiCallLogRepository.findInRange(startAt, endAt);
        long successCalls = logs.stream()
                .filter(log -> log.getStatus() == AiCallStatus.SUCCESS)
                .count();

        assertThat(metrics.totalAiCalls()).isEqualTo(logs.size());
        assertThat(metrics.aiSuccessRate())
                .isEqualTo(logs.isEmpty() ? 0.0 : Math.round(successCalls * 10000.0 / logs.size()) / 100.0);
    }

    private String url(String path) {
        return "http://localhost:" + port + path;
    }
}
