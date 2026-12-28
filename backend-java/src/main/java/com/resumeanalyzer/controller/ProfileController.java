package com.resumeanalyzer.controller;

import com.resumeanalyzer.dto.ChangePasswordRequest;
import com.resumeanalyzer.dto.ChangePasswordResponse;
import com.resumeanalyzer.dto.DeleteAccountRequest;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.UpdateProfileRequest;
import com.resumeanalyzer.dto.UpdateProfileResponse;
import com.resumeanalyzer.dto.UserProfileResponse;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.security.RefreshTokenService;
import com.resumeanalyzer.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/profile")
@Tag(name = "Profile", description = "Endpoints for authenticated user profile and account management")
public class ProfileController {

    private final ProfileService profileService;
    private final CurrentUserService currentUserService;
    private final RefreshTokenService refreshTokenService;

    public ProfileController(
            ProfileService profileService,
            CurrentUserService currentUserService,
            RefreshTokenService refreshTokenService
    ) {
        this.profileService = profileService;
        this.currentUserService = currentUserService;
        this.refreshTokenService = refreshTokenService;
    }

    @GetMapping
    @Operation(summary = "Get current user profile", description = "Returns profile details and account summary counts for the authenticated user.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile retrieved successfully"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<UserProfileResponse> getProfile() {
        Long userId = currentUserService.requireCurrentUserId();
        return ResponseEntity.ok(profileService.getProfile(userId));
    }

    @PutMapping
    @Operation(summary = "Update profile name and email", description = "Updates name and email transactionally, cascading email changes across resume history and notifications.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Profile updated successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failure"),
            @ApiResponse(responseCode = "401", description = "Authentication required"),
            @ApiResponse(responseCode = "409", description = "Email already exists")
    })
    public ResponseEntity<UpdateProfileResponse> updateProfile(@Valid @RequestBody UpdateProfileRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        return ResponseEntity.ok(profileService.updateProfile(userId, request));
    }

    @PutMapping("/password")
    @Operation(summary = "Change password", description = "Verifies current password, updates BCrypt hash, revokes all prior refresh-token sessions, and issues a fresh access/refresh pair for the current session.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Password changed successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failure or incorrect current password"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<ChangePasswordResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        ProfileService.PasswordChangeResult result = profileService.changePassword(userId, request);
        ResponseCookie rotatedCookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, rotatedCookie.toString())
                .body(result.body());
    }

    @DeleteMapping
    @Operation(summary = "Delete account", description = "Verifies current password, deletes user account, resume history, notifications, and refresh tokens atomically, and clears the refresh cookie.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Account deleted successfully"),
            @ApiResponse(responseCode = "400", description = "Missing or incorrect current password"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<MessageResponse> deleteAccount(@Valid @RequestBody DeleteAccountRequest request) {
        Long userId = currentUserService.requireCurrentUserId();
        MessageResponse response = profileService.deleteAccount(userId, request);
        ResponseCookie clearCookie = refreshTokenService.buildClearRefreshCookie();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(response);
    }
}
