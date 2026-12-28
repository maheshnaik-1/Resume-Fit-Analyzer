package com.resumeanalyzer.security;

import com.resumeanalyzer.repository.UserRepository;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Database-backed per-user access-token version validator providing immediate,
 * restart-safe JWT revocation after password changes, logout-all, and account deletion.
 *
 * <p>Each issued access token carries a {@code tv} (token version) claim equal to
 * the user's persisted {@code users.token_version} value (default {@code 0}).
 * Password changes and logout-all atomically increment {@code users.token_version}
 * inside the database transaction. During JWT validation, every authenticated request
 * performs one lightweight primary-key column lookup
 * ({@code SELECT token_version FROM users WHERE id = ?}) with no mutable in-memory
 * cache, ensuring revoked tokens can never become valid again after an application
 * restart or across concurrent updates.
 */
@Service
public class AccessTokenRevocationService implements OAuth2TokenValidator<Jwt> {

    public static final String TOKEN_VERSION_CLAIM = "tv";

    private static final OAuth2Error REVOKED_TOKEN_ERROR = new OAuth2Error(
            "invalid_token",
            "Access token has been revoked.",
            null
    );

    private final UserRepository userRepository;

    public AccessTokenRevocationService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public long getCurrentVersion(Long userId) {
        if (userId == null) {
            return 0L;
        }
        return userRepository.findTokenVersionById(userId)
                .map(v -> v != null ? v : 0L)
                .orElse(0L);
    }

    /**
     * Atomically increments the user's persistent {@code token_version} and returns
     * the updated value directly from the database.
     */
    @Transactional
    public long revokeAllAccessTokensForUser(Long userId) {
        if (userId == null) {
            return 0L;
        }
        userRepository.incrementTokenVersion(userId);
        return userRepository.findTokenVersionById(userId)
                .map(v -> v != null ? v : 0L)
                .orElse(0L);
    }

    @Override
    @Transactional(readOnly = true)
    public OAuth2TokenValidatorResult validate(Jwt jwt) {
        if (jwt == null) {
            return OAuth2TokenValidatorResult.failure(REVOKED_TOKEN_ERROR);
        }

        Long userId = parseUserId(jwt.getSubject());
        if (userId == null) {
            // Let standard authentication checks handle malformed subjects.
            return OAuth2TokenValidatorResult.success();
        }

        Optional<Long> persistedVersionOpt = userRepository.findTokenVersionById(userId);
        if (persistedVersionOpt.isEmpty()) {
            // Account has been deleted or is no longer active.
            return OAuth2TokenValidatorResult.failure(REVOKED_TOKEN_ERROR);
        }

        long currentVersion = persistedVersionOpt.get() != null ? persistedVersionOpt.get() : 0L;
        long tokenVersion = extractTokenVersion(jwt);

        if (tokenVersion != currentVersion) {
            return OAuth2TokenValidatorResult.failure(REVOKED_TOKEN_ERROR);
        }

        return OAuth2TokenValidatorResult.success();
    }

    private long extractTokenVersion(Jwt jwt) {
        Object raw = jwt.getClaim(TOKEN_VERSION_CLAIM);
        if (raw == null) {
            return 0L;
        }
        if (raw instanceof Number number) {
            return number.longValue();
        }
        if (raw instanceof String str) {
            try {
                return Long.parseLong(str.trim());
            } catch (NumberFormatException ignored) {
                return -1L;
            }
        }
        return -1L;
    }

    private Long parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(subject.trim());
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
