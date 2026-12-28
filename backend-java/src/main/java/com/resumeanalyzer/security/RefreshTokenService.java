package com.resumeanalyzer.security;

import com.resumeanalyzer.config.JwtProperties;
import com.resumeanalyzer.entity.RefreshToken;
import com.resumeanalyzer.exception.RefreshTokenConflictException;
import com.resumeanalyzer.repository.RefreshTokenRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseCookie;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

/**
 * Manages opaque rotating refresh tokens stored exclusively as SHA-256 hashes.
 * Uses a ReentrantLock around a TransactionTemplate + atomic conditional UPDATE so
 * SQLite never hits a SHARED->RESERVED write-upgrade deadlock on simultaneous refreshes.
 * Revocation outcomes are returned (not thrown) from inside TransactionTemplate so
 * revocation writes ALWAYS commit cleanly before exceptions propagate to callers.
 */
@Service
public class RefreshTokenService {

    private static final Logger logger = LoggerFactory.getLogger(RefreshTokenService.class);
    private static final int TOKEN_BYTE_LENGTH = 32;
    /**
     * Fixed-width UTC ISO-8601 formatter (always 24 chars, millisecond precision) so
     * persisted timestamps sort consistently in both SQLite and Java.
     */
    public static final DateTimeFormatter UTC_MILLIS_FORMATTER =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'").withZone(ZoneOffset.UTC);

    private sealed interface RotateOutcome {
        record Success(RotatedRefreshToken token) implements RotateOutcome {}
        record Conflict(String message) implements RotateOutcome {}
        record Invalid(String message) implements RotateOutcome {}
    }

    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties properties;
    private final TransactionTemplate transactionTemplate;
    private final SecureRandom secureRandom = new SecureRandom();
    private final ReentrantLock rotationLock = new ReentrantLock();

    public RefreshTokenService(
            RefreshTokenRepository refreshTokenRepository,
            JwtProperties properties,
            PlatformTransactionManager transactionManager
    ) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.properties = properties;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Transactional
    public IssuedRefreshToken issueNewFamily(Long userId) {
        return createToken(userId, UUID.randomUUID().toString());
    }

    /**
     * Atomically rotates a refresh token.
     * - Serializes concurrent rotate attempts within this JVM so SQLite does not throw SQLITE_BUSY
     *   during SHARED->RESERVED upgrade; atomic conditional UPDATE still guards multi-process safety.
     * - Recently rotated token (within grace window): throws RefreshTokenConflictException (HTTP 409)
     *   WITHOUT revoking the family.
     * - Previously revoked token outside grace window (or revoked for LOGOUT/REUSE): commits family
     *   revocation first, then throws BadCredentialsException (HTTP 401).
     */
    public RotatedRefreshToken rotate(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new BadCredentialsException("Missing refresh token.");
        }

        RotateOutcome outcome;
        rotationLock.lock();
        try {
            outcome = transactionTemplate.execute(status -> doRotate(rawRefreshToken));
        } finally {
            rotationLock.unlock();
        }

        if (outcome instanceof RotateOutcome.Success success) {
            return success.token();
        }
        if (outcome instanceof RotateOutcome.Conflict conflict) {
            throw new RefreshTokenConflictException(conflict.message());
        }
        if (outcome instanceof RotateOutcome.Invalid invalid) {
            throw new BadCredentialsException(invalid.message());
        }
        throw new BadCredentialsException("Invalid refresh token.");
    }

    private RotateOutcome doRotate(String rawRefreshToken) {
        String tokenHash = hashToken(rawRefreshToken);
        Optional<RefreshToken> existingOpt = refreshTokenRepository.findByTokenHash(tokenHash);
        if (existingOpt.isEmpty()) {
            return new RotateOutcome.Invalid("Invalid refresh token.");
        }

        RefreshToken existing = existingOpt.get();
        Instant now = Instant.now();
        String nowIso = formatTimestamp(now);

        if (!Instant.parse(existing.getExpiresAt()).isAfter(now)) {
            refreshTokenRepository.revokeByTokenHash(tokenHash, nowIso, RefreshToken.REASON_LOGOUT);
            return new RotateOutcome.Invalid("Refresh token has expired. Please log in again.");
        }

        int claimed = refreshTokenRepository.claimForRotation(
                existing.getId(),
                nowIso,
                RefreshToken.REASON_ROTATED,
                nowIso
        );

        if (claimed == 1) {
            IssuedRefreshToken successor = createToken(existing.getUserId(), existing.getFamilyId());
            refreshTokenRepository.setReplacedById(existing.getId(), successor.id());
            return new RotateOutcome.Success(new RotatedRefreshToken(existing.getUserId(), successor));
        }

        // Token was already claimed/revoked or expired concurrently — reload authoritative state.
        RefreshToken current = refreshTokenRepository.findById(existing.getId()).orElse(existing);
        if (RefreshToken.REASON_ROTATED.equals(current.getRevokedReason()) && current.getRevokedAt() != null) {
            Instant revokedAt = Instant.parse(current.getRevokedAt());
            long elapsedMillis = Duration.between(revokedAt, now).toMillis();
            if (elapsedMillis >= 0 && elapsedMillis <= properties.getRefreshGraceSeconds() * 1000L) {
                logger.debug("Concurrent refresh detected within {}s grace window for family {}",
                        properties.getRefreshGraceSeconds(), current.getFamilyId());
                return new RotateOutcome.Conflict("Refresh token rotation already in progress. Please retry.");
            }
        }

        // Replay of a revoked token outside grace window or after logout — commit full family revocation.
        logger.warn("Refresh token replay detected for user {} family {}. Revoking family.",
                current.getUserId(), current.getFamilyId());
        refreshTokenRepository.revokeFamily(current.getFamilyId(), nowIso, RefreshToken.REASON_REUSE);
        return new RotateOutcome.Invalid("Refresh token is no longer valid. Please log in again.");
    }

    @Transactional
    public void revokeToken(String rawRefreshToken) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            return;
        }
        String tokenHash = hashToken(rawRefreshToken);
        refreshTokenRepository.revokeByTokenHash(tokenHash, formatTimestamp(Instant.now()), RefreshToken.REASON_LOGOUT);
    }

    @Transactional
    public void revokeAllForUser(Long userId) {
        revokeAllForUser(userId, RefreshToken.REASON_LOGOUT_ALL);
    }

    @Transactional
    public void revokeAllForUser(Long userId, String reason) {
        if (userId == null) {
            return;
        }
        String effectiveReason = (reason != null && !reason.isBlank()) ? reason : RefreshToken.REASON_LOGOUT_ALL;
        refreshTokenRepository.revokeAllForUser(userId, formatTimestamp(Instant.now()), effectiveReason);
    }

    public ResponseCookie buildRefreshCookie(String rawRefreshToken) {
        Duration maxAge = Duration.ofDays(properties.getRefreshTokenTtlDays());
        return ResponseCookie.from(properties.getCookieName(), rawRefreshToken)
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path(properties.getCookiePath())
                .maxAge(maxAge)
                .build();
    }

    public ResponseCookie buildClearRefreshCookie() {
        return ResponseCookie.from(properties.getCookieName(), "")
                .httpOnly(true)
                .secure(properties.isCookieSecure())
                .sameSite(properties.getCookieSameSite())
                .path(properties.getCookiePath())
                .maxAge(Duration.ZERO)
                .build();
    }

    public String hashToken(String rawToken) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hashBytes);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm not available", ex);
        }
    }

    public String formatTimestamp(Instant instant) {
        return UTC_MILLIS_FORMATTER.format(instant);
    }

    private IssuedRefreshToken createToken(Long userId, String familyId) {
        byte[] bytes = new byte[TOKEN_BYTE_LENGTH];
        secureRandom.nextBytes(bytes);
        String rawToken = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        String hash = hashToken(rawToken);

        Instant now = Instant.now();
        Instant expiresAt = now.plus(Duration.ofDays(properties.getRefreshTokenTtlDays()));

        RefreshToken entity = new RefreshToken(
                userId,
                hash,
                familyId,
                formatTimestamp(now),
                formatTimestamp(expiresAt)
        );
        RefreshToken saved = refreshTokenRepository.save(entity);
        return new IssuedRefreshToken(saved.getId(), rawToken, familyId, expiresAt);
    }

    public record IssuedRefreshToken(Long id, String rawToken, String familyId, Instant expiresAt) {}

    public record RotatedRefreshToken(Long userId, IssuedRefreshToken successor) {}
}
