package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.NotificationActionResponse;
import com.resumeanalyzer.dto.NotificationDto;
import com.resumeanalyzer.dto.NotificationPageDto;
import com.resumeanalyzer.security.AuthenticatedUser;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.service.NotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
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
    @Operation(summary = "Get current user notifications", description = "Retrieves recent notifications ordered by created_at DESC, id DESC for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameter"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<List<NotificationDto>> getMyNotifications(
            @Parameter(description = "Maximum number of notifications to return (1-50)")
            @RequestParam(value = "limit", defaultValue = "10") int limit,
            @Parameter(description = "Number of notifications to skip (>= 0)")
            @RequestParam(value = "offset", defaultValue = "0") int offset
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.getNotifications(currentUser.normalizedEmail(), limit, offset));
    }

    @GetMapping("/notifications/page")
    @Operation(summary = "Get paginated notifications with counts", description = "Returns paginated notifications along with accurate unread_count, total_count, and has_more metadata.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification page retrieved successfully"),
            @ApiResponse(responseCode = "400", description = "Invalid pagination parameter"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<NotificationPageDto> getMyNotificationPage(
            @Parameter(description = "Maximum number of notifications to return (1-50)")
            @RequestParam(value = "limit", defaultValue = "10") int limit,
            @Parameter(description = "Number of notifications to skip (>= 0)")
            @RequestParam(value = "offset", defaultValue = "0") int offset
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.getNotificationPage(currentUser.normalizedEmail(), limit, offset));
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

    @PatchMapping("/notifications/{id}/read")
    @Operation(summary = "Mark one notification as read", description = "Marks a single owned notification as read. Returns 404 for nonexistent or non-owned IDs.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification marked as read"),
            @ApiResponse(responseCode = "400", description = "Invalid notification ID"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "Notification not found")
    })
    public ResponseEntity<NotificationActionResponse> markOneAsRead(
            @Parameter(description = "Notification ID", required = true)
            @PathVariable("id") Long id
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.markOneAsRead(id, currentUser.normalizedEmail()));
    }

    @PostMapping("/notifications/read")
    @Operation(summary = "Mark all current user notifications as read", description = "Marks all unread notifications for the authenticated user as read.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notifications marked as read successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<NotificationActionResponse> markMyNotificationsAsRead() {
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
    public ResponseEntity<NotificationActionResponse> markNotificationsAsRead(
            @Parameter(description = "User account email address", required = true)
            @PathVariable("email") String email
    ) {
        AuthenticatedUser currentUser = currentUserService.requireMatchingEmail(email);
        return ResponseEntity.ok(notificationService.markNotificationsAsRead(currentUser.normalizedEmail()));
    }

    @DeleteMapping("/notifications/{id}")
    @Operation(summary = "Delete one notification", description = "Deletes a single owned notification. Returns 404 for nonexistent or non-owned IDs.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Notification deleted"),
            @ApiResponse(responseCode = "400", description = "Invalid notification ID"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "404", description = "Notification not found")
    })
    public ResponseEntity<NotificationActionResponse> deleteOne(
            @Parameter(description = "Notification ID", required = true)
            @PathVariable("id") Long id
    ) {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.deleteOne(id, currentUser.normalizedEmail()));
    }

    @DeleteMapping("/notifications")
    @Operation(summary = "Clear all notifications", description = "Deletes all notifications belonging to the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "All notifications cleared"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<NotificationActionResponse> clearAll() {
        AuthenticatedUser currentUser = currentUserService.requireCurrentUser();
        return ResponseEntity.ok(notificationService.clearAll(currentUser.normalizedEmail()));
    }
}
