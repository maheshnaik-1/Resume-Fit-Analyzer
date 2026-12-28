package com.resumeanalyzer.repository;

import com.resumeanalyzer.entity.RefreshToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface RefreshTokenRepository extends JpaRepository<RefreshToken, Long> {

    Optional<RefreshToken> findByTokenHash(String tokenHash);

    /**
     * Atomically claims an active, unexpired refresh token for rotation.
     * Uses SQLite unixepoch(..., 'subsec') so legacy variable-precision ISO-8601
     * strings (e.g. '...Z' vs '...123456Z') and fixed-width UTC timestamps compare accurately.
     * Returns 1 only for the single winning transaction; concurrent duplicates receive 0.
     */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(value = """
            UPDATE refresh_tokens
               SET revoked_at = :revokedAt,
                   revoked_reason = :reason
             WHERE id = :id
               AND revoked_at IS NULL
               AND unixepoch(expires_at, 'subsec') > unixepoch(:now, 'subsec')
            """, nativeQuery = true)
    int claimForRotation(
            @Param("id") Long id,
            @Param("revokedAt") String revokedAt,
            @Param("reason") String reason,
            @Param("now") String now
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE RefreshToken rt SET rt.replacedById = :replacedById WHERE rt.id = :id")
    int setReplacedById(@Param("id") Long id, @Param("replacedById") Long replacedById);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :revokedAt,
                   rt.revokedReason = :reason
             WHERE rt.familyId = :familyId
               AND rt.revokedAt IS NULL
            """)
    int revokeFamily(
            @Param("familyId") String familyId,
            @Param("revokedAt") String revokedAt,
            @Param("reason") String reason
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :revokedAt,
                   rt.revokedReason = :reason
             WHERE rt.userId = :userId
               AND rt.revokedAt IS NULL
            """)
    int revokeAllForUser(
            @Param("userId") Long userId,
            @Param("revokedAt") String revokedAt,
            @Param("reason") String reason
    );

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            UPDATE RefreshToken rt
               SET rt.revokedAt = :revokedAt,
                   rt.revokedReason = :reason
             WHERE rt.tokenHash = :tokenHash
               AND rt.revokedAt IS NULL
            """)
    int revokeByTokenHash(
            @Param("tokenHash") String tokenHash,
            @Param("revokedAt") String revokedAt,
            @Param("reason") String reason
    );

    long countByUserIdAndRevokedAtIsNull(Long userId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM RefreshToken rt WHERE rt.userId = :userId")
    int deleteByUserId(@Param("userId") Long userId);
}
