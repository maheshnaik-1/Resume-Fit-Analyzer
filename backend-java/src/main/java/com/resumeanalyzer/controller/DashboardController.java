package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.DashboardAnalyticsDto;
import com.resumeanalyzer.dto.DashboardStatsDto;
import com.resumeanalyzer.security.AuthenticatedUser;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.service.DashboardAnalyticsService;
import com.resumeanalyzer.service.DashboardStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Dashboard", description = "Endpoints for aggregated user dashboard metrics and analytics")
public class DashboardController {

    private final DashboardStatsService dashboardStatsService;
    private final DashboardAnalyticsService dashboardAnalyticsService;
    private final CurrentUserService currentUserService;

    public DashboardController(
            DashboardStatsService dashboardStatsService,
            DashboardAnalyticsService dashboardAnalyticsService,
            CurrentUserService currentUserService
    ) {
        this.dashboardStatsService = dashboardStatsService;
        this.dashboardAnalyticsService = dashboardAnalyticsService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/dashboard-stats")
    @Operation(summary = "Get current user dashboard statistics", description = "Computes aggregated ATS metrics for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dashboard statistics returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<DashboardStatsDto> getMyDashboardStats() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(dashboardStatsService.getDashboardStats(currentUser.normalizedEmail()));
    }

    @GetMapping("/dashboard-analytics")
    @Operation(summary = "Get detailed dashboard analytics", description = "Returns ATS trend points, company/role score statistics, and missing-skill frequency coverage for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Analytics returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<DashboardAnalyticsDto> getMyDashboardAnalytics() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(dashboardAnalyticsService.getAnalytics(currentUser.normalizedEmail()));
    }

    @GetMapping("/dashboard-stats/{email}")
    @Operation(summary = "Get dashboard statistics (legacy route)", description = "Returns stats only when the supplied email matches the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Dashboard statistics returned successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: email does not match authenticated user")
    })
    public ResponseEntity<DashboardStatsDto> getDashboardStats(
            @Parameter(description = "User account email address", required = true)
            @PathVariable("email") String email
    ) {
        AuthenticatedUser currentUser = currentUserService.requireMatchingEmail(email);
        DashboardStatsDto stats = dashboardStatsService.getDashboardStats(currentUser.normalizedEmail());
        return ResponseEntity.ok(stats);
    }
}
