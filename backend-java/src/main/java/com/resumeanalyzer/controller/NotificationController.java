package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.NotificationDto;
import com.resumeanalyzer.security.AuthenticatedUser;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@Tag(name = "Notifications", description = "Endpoints for authenticated user notifications and alerts")
public class NotificationController {

    private final NotificationService notificationService;
    private final CurrentUserService currentUserService;

    public NotificationController(NotificationService notificationService, CurrentUserService currentUserService) {
        this.notificationService = notificationService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/notifications")
    @Operation(summary = "Get current user notifications", description = "Retrieves the recent notifications for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<List<NotificationDto>> getMyNotifications() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.getNotifications(currentUser.normalizedEmail()));
    }

    @GetMapping("/notifications/{email}")
    @Operation(summary = "Get user notifications (legacy route)", description = "Retrieves notifications only when the supplied email matches the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: email does not match authenticated user")
    })
    public ResponseEntity<List<NotificationDto>> getNotifications(
            @Parameter(description = "User account email address", required = true)
            @PathVariable("email") String email
    ) {
        AuthenticatedUser currentUser = currentUserService.requireMatchingEmail(email);
        List<NotificationDto> notifications = notificationService.getNotifications(currentUser.normalizedEmail());
        return ResponseEntity.ok(notifications);
    }

    @PostMapping("/notifications/read")
    @Operation(summary = "Mark all current user notifications as read", description = "Marks all unread notifications for the authenticated user as read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications marked as read successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<MessageResponse> markMyNotificationsAsRead() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.markNotificationsAsRead(currentUser.normalizedEmail()));
    }

    @PostMapping("/notifications/read/{email}")
    @Operation(summary = "Mark all notifications as read (legacy route)", description = "Marks notifications read only when the supplied email matches the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications marked as read successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "403", description = "Forbidden: email does not match authenticated user")
    })
    public ResponseEntity<MessageResponse> markNotificationsAsRead(
            @Parameter(description = "User account email address", required = true)
            @PathVariable("email") String email
    ) {
        AuthenticatedUser currentUser = currentUserService.requireMatchingEmail(email);
        MessageResponse response = notificationService.markNotificationsAsRead(currentUser.normalizedEmail());
        return ResponseEntity.ok(response);
    }
}
