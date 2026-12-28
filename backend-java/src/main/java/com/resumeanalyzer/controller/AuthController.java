package com.resumeanalyzer.controller;

import com.resumeanalyzer.config.JwtProperties;
import com.resumeanalyzer.dto.AuthRefreshResponse;
import com.resumeanalyzer.dto.ErrorDetailResponse;
import com.resumeanalyzer.dto.LoginResponse;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.SignupResponse;
import com.resumeanalyzer.dto.UserLoginRequest;
import com.resumeanalyzer.dto.UserSignupRequest;
import com.resumeanalyzer.security.CurrentUserService;
import com.resumeanalyzer.security.OriginValidationService;
import com.resumeanalyzer.security.RefreshTokenService;
import com.resumeanalyzer.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Tag(name = "Authentication", description = "Endpoints for user registration, login, token refresh, and logout")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenService refreshTokenService;
    private final OriginValidationService originValidationService;
    private final CurrentUserService currentUserService;
    private final JwtProperties jwtProperties;

    public AuthController(
            AuthService authService,
            RefreshTokenService refreshTokenService,
            OriginValidationService originValidationService,
            CurrentUserService currentUserService,
            JwtProperties jwtProperties
    ) {
        this.authService = authService;
        this.refreshTokenService = refreshTokenService;
        this.originValidationService = originValidationService;
        this.currentUserService = currentUserService;
        this.jwtProperties = jwtProperties;
    }

    @PostMapping("/signup")
    @Operation(summary = "Register a new user", description = "Creates a new user account with normalized email and BCrypt-hashed password, and issues access/refresh tokens.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "User registered successfully"),
            @ApiResponse(responseCode = "400", description = "Validation failure"),
            @ApiResponse(responseCode = "409", description = "Email already exists")
    })
    public ResponseEntity<SignupResponse> signup(@Valid @RequestBody UserSignupRequest request) {
        AuthService.AuthResult<SignupResponse> result = authService.signup(request);
        ResponseCookie cookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.body());
    }

    @PostMapping("/login")
    @Operation(summary = "Authenticate user", description = "Authenticates user credentials and issues a short-lived Bearer JWT plus an HttpOnly rotating refresh cookie.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Login successful"),
            @ApiResponse(responseCode = "400", description = "Validation failure"),
            @ApiResponse(responseCode = "401", description = "Invalid email or password")
    })
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody UserLoginRequest request) {
        AuthService.AuthResult<LoginResponse> result = authService.login(request);
        ResponseCookie cookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.toString())
                .body(result.body());
    }

    @PostMapping("/auth/refresh")
    @Operation(summary = "Refresh access token", description = "Rotates the HttpOnly refresh token atomically and returns a new short-lived Bearer access token. Enforces strict Origin validation.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Token refreshed successfully"),
            @ApiResponse(responseCode = "401", description = "Missing, invalid, expired, or reused refresh token"),
            @ApiResponse(responseCode = "403", description = "Invalid request origin"),
            @ApiResponse(responseCode = "409", description = "Concurrent refresh rotation already in progress")
    })
    public ResponseEntity<?> refresh(HttpServletRequest request) {
        originValidationService.validateCookieRequestOrigin(request);
        String rawToken = extractRefreshCookie(request);
        try {
            AuthService.AuthResult<AuthRefreshResponse> result = authService.refresh(rawToken);
            ResponseCookie rotatedCookie = refreshTokenService.buildRefreshCookie(result.rawRefreshToken());
            return ResponseEntity.ok()
                    .header(HttpHeaders.SET_COOKIE, rotatedCookie.toString())
                    .body(result.body());
        } catch (BadCredentialsException ex) {
            ResponseCookie clearCookie = refreshTokenService.buildClearRefreshCookie();
            return ResponseEntity.status(401)
                    .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                    .body(new ErrorDetailResponse(ex.getMessage()));
        }
    }

    @PostMapping("/auth/logout")
    @Operation(summary = "Logout current session", description = "Revokes the current refresh token in SQLite and clears the refresh cookie. Existing access tokens remain valid until expiry (max 15 min).")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged out successfully"),
            @ApiResponse(responseCode = "403", description = "Invalid request origin")
    })
    public ResponseEntity<MessageResponse> logout(HttpServletRequest request) {
        originValidationService.validateCookieRequestOrigin(request);
        String rawToken = extractRefreshCookie(request);
        MessageResponse response = authService.logout(rawToken);
        ResponseCookie clearCookie = refreshTokenService.buildClearRefreshCookie();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(response);
    }

    @PostMapping("/auth/logout-all")
    @Operation(summary = "Logout all sessions", description = "Revokes every active refresh token for the authenticated user and clears the refresh cookie. Existing access tokens remain valid until expiry.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Logged out from all sessions"),
            @ApiResponse(responseCode = "401", description = "Authentication required")
    })
    public ResponseEntity<MessageResponse> logoutAll() {
        Long userId = currentUserService.requireCurrentUserId();
        MessageResponse response = authService.logoutAll(userId);
        ResponseCookie clearCookie = refreshTokenService.buildClearRefreshCookie();
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, clearCookie.toString())
                .body(response);
    }

    private String extractRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String cookieName = jwtProperties.getCookieName();
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
