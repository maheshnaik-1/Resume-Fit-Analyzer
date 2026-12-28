package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.ChangePasswordRequest;
import com.resumeanalyzer.dto.ChangePasswordResponse;
import com.resumeanalyzer.dto.DeleteAccountRequest;
import com.resumeanalyzer.dto.MessageResponse;
import com.resumeanalyzer.dto.UpdateProfileRequest;
import com.resumeanalyzer.dto.UpdateProfileResponse;
import com.resumeanalyzer.dto.UserProfileResponse;
import com.resumeanalyzer.entity.RefreshToken;
import com.resumeanalyzer.entity.User;
import com.resumeanalyzer.exception.DuplicateEmailException;
import com.resumeanalyzer.repository.NotificationRepository;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import com.resumeanalyzer.repository.UserRepository;
import com.resumeanalyzer.security.AccessTokenRevocationService;
import com.resumeanalyzer.security.JwtTokenService;
import com.resumeanalyzer.security.RefreshTokenService;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Handles authenticated self-service profile viewing, name/email editing with
 * atomic transactional email cascading, password change with session rotation,
 * and password-verified account deletion.
 */
@Service
public class ProfileService {

    private final UserRepository userRepository;
    private final ResumeHistoryRepository resumeHistoryRepository;
    private final NotificationRepository notificationRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenService refreshTokenService;
    private final AccessTokenRevocationService accessTokenRevocationService;

    public ProfileService(
            UserRepository userRepository,
            ResumeHistoryRepository resumeHistoryRepository,
            NotificationRepository notificationRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtTokenService jwtTokenService,
            RefreshTokenService refreshTokenService,
            AccessTokenRevocationService accessTokenRevocationService
    ) {
        this.userRepository = userRepository;
        this.resumeHistoryRepository = resumeHistoryRepository;
        this.notificationRepository = notificationRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenService = refreshTokenService;
        this.accessTokenRevocationService = accessTokenRevocationService;
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getProfile(Long userId) {
        User user = requireActiveUser(userId);
        String cleanEmail = normalizeEmail(user.getEmail());
        long totalAnalyses = resumeHistoryRepository.countByNormalizedEmail(cleanEmail);
        long unreadNotifications = notificationRepository.countUnreadByNormalizedEmail(cleanEmail);

        return new UserProfileResponse(
                user.getId(),
                user.getName(),
                cleanEmail,
                totalAnalyses,
                unreadNotifications
        );
    }

    @Transactional
    public UpdateProfileResponse updateProfile(Long userId, UpdateProfileRequest request) {
        User user = requireActiveUser(userId);
        String oldEmail = normalizeEmail(user.getEmail());
        String newEmail = normalizeEmail(request.email());
        String newName = request.name().trim();

        boolean emailChanged = !oldEmail.equals(newEmail);
        if (emailChanged && userRepository.existsByNormalizedEmailAndIdNot(newEmail, userId)) {
            throw new DuplicateEmailException("Email already exists");
        }

        user.setName(newName);
        user.setEmail(newEmail);
        // Flush users update immediately so any UNIQUE constraint violation fails before cascading.
        userRepository.saveAndFlush(user);

        // Always normalize legacy casing/whitespace across associated records when email changes
        // (or if stored user email wasn't previously normalized).
        if (emailChanged || !oldEmail.equals(user.getEmail())) {
            resumeHistoryRepository.updateEmailByNormalizedEmail(oldEmail, newEmail);
            notificationRepository.updateEmailByNormalizedEmail(oldEmail, newEmail);
        }

        return new UpdateProfileResponse(
                "Profile updated successfully",
                newName,
                newEmail,
                emailChanged
        );
    }

    @Transactional
    public PasswordChangeResult changePassword(Long userId, ChangePasswordRequest request) {
        User user = requireActiveUser(userId);

        // Return 400 (IllegalArgumentException) instead of 401 so frontend apiFetch does not treat
        // a wrong current-password entry as an expired JWT and trigger a refresh/logout loop.
        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }

        if (!request.newPassword().equals(request.confirmPassword())) {
            throw new IllegalArgumentException("New password and confirmation do not match.");
        }

        if (passwordEncoder.matches(request.newPassword(), user.getPassword())) {
            throw new IllegalArgumentException("New password must be different from your current password.");
        }

        user.setPassword(passwordEncoder.encode(request.newPassword()));
        userRepository.saveAndFlush(user);

        // Revoke ALL existing refresh-token sessions and immediately invalidate ALL prior access tokens
        // (other tabs/devices must re-authenticate), then issue a fresh access + refresh pair for this session.
        refreshTokenService.revokeAllForUser(userId, RefreshToken.REASON_PASSWORD_CHANGE);
        accessTokenRevocationService.revokeAllAccessTokensForUser(userId);
        RefreshTokenService.IssuedRefreshToken newRefresh = refreshTokenService.issueNewFamily(userId);
        JwtTokenService.IssuedAccessToken newAccess = jwtTokenService.issueAccessToken(user);

        ChangePasswordResponse body = new ChangePasswordResponse(
                "Password changed successfully",
                newAccess.accessToken(),
                newAccess.tokenType(),
                newAccess.expiresIn()
        );
        return new PasswordChangeResult(body, newRefresh.rawToken());
    }

    @Transactional
    public MessageResponse deleteAccount(Long userId, DeleteAccountRequest request) {
        User user = requireActiveUser(userId);

        if (!passwordEncoder.matches(request.currentPassword(), user.getPassword())) {
            throw new IllegalArgumentException("Current password is incorrect.");
        }

        String cleanEmail = normalizeEmail(user.getEmail());

        // Delete dependent records explicitly in one atomic transaction.
        // Deleting the users row immediately causes AccessTokenRevocationService to reject any existing JWT.
        refreshTokenRepository.deleteByUserId(userId);
        notificationRepository.deleteByNormalizedEmail(cleanEmail);
        resumeHistoryRepository.deleteByNormalizedEmail(cleanEmail);
        userRepository.deleteById(userId);

        return new MessageResponse("Account deleted successfully");
    }

    private User requireActiveUser(Long userId) {
        if (userId == null) {
            throw new BadCredentialsException("Authentication required.");
        }
        return userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("Account is no longer active."));
    }

    private String normalizeEmail(String email) {
        return email != null ? email.trim().toLowerCase() : "";
    }

    public record PasswordChangeResult(ChangePasswordResponse body, String rawRefreshToken) {}
}
