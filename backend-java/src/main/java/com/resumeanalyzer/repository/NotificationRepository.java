package com.resumeanalyzer.repository;

import com.resumeanalyzer.entity.Notification;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * Retrieves the latest 10 notifications for a user ordered by created_at descending.
     * Preserved for backward compatibility with existing tests.
     */
    List<Notification> findTop10ByEmailOrderByCreatedAtDesc(String email);

    @Query(
            value = """
                    SELECT * FROM notifications
                    WHERE LOWER(TRIM(email)) = LOWER(TRIM(:email))
                    ORDER BY created_at DESC, id DESC
                    LIMIT :limit OFFSET :offset
                    """,
            nativeQuery = true
    )
    List<Notification> findPageByNormalizedEmail(
            @Param("email") String email,
            @Param("limit") int limit,
            @Param("offset") int offset
    );

    @Query("SELECT COUNT(n) FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email))")
    long countByNormalizedEmail(@Param("email") String email);

    @Query("SELECT COUNT(n) FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email)) AND (n.isRead IS NULL OR n.isRead = 0)")
    long countUnreadByNormalizedEmail(@Param("email") String email);

    @Query("""
            SELECT COUNT(n) > 0 FROM Notification n
            WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email))
              AND n.historyId = :historyId
              AND ((:type IS NULL AND n.type IS NULL) OR n.type = :type)
            """)
    boolean existsByNormalizedEmailAndHistoryIdAndType(
            @Param("email") String email,
            @Param("historyId") Long historyId,
            @Param("type") String type
    );

    /**
     * Marks all notifications as read for a given user email.
     * Preserved for backward compatibility with existing repository tests.
     */
    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.isRead = 1 WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email))")
    int markAllAsReadByEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.isRead = 1 WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email)) AND (n.isRead IS NULL OR n.isRead = 0)")
    int markAllUnreadAsReadByNormalizedEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.email = :newEmail WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:oldEmail))")
    int updateEmailByNormalizedEmail(@Param("oldEmail") String oldEmail, @Param("newEmail") String newEmail);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email))")
    int deleteByNormalizedEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email)) AND n.historyId = :historyId")
    int deleteByNormalizedEmailAndHistoryId(@Param("email") String email, @Param("historyId") Long historyId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query(
            value = """
                    INSERT OR IGNORE INTO notifications (email, message, type, is_read, created_at, history_id)
                    VALUES (:email, :message, :type, :isRead, :createdAt, :historyId)
                    """,
            nativeQuery = true
    )
    int insertIgnore(
            @Param("email") String email,
            @Param("message") String message,
            @Param("type") String type,
            @Param("isRead") int isRead,
            @Param("createdAt") String createdAt,
            @Param("historyId") Long historyId
    );
}
