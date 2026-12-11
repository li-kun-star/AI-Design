package com.aidesign.admin;

import com.aidesign.admin.dto.DashboardMetricsDto;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/dashboard")
public class AdminDashboardController {

    private final DashboardMetricsService dashboardMetricsService;

    public AdminDashboardController(DashboardMetricsService dashboardMetricsService) {
        this.dashboardMetricsService = dashboardMetricsService;
    }

    @GetMapping("/metrics")
    public DashboardMetricsDto metrics(@RequestParam("range") String range) {
        return dashboardMetricsService.compute(range);
    }
}
