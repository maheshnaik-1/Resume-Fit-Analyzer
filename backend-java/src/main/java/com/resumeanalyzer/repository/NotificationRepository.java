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
     * Exact V1.0 Python equivalent:
     * SELECT message, type, created_at, is_read FROM notifications WHERE email = ? ORDER BY created_at DESC LIMIT 10
     */
    List<Notification> findTop10ByEmailOrderByCreatedAtDesc(String email);

    /**
     * Marks all notifications as read for a given user email.
     * Exact V1.0 Python equivalent:
     * UPDATE notifications SET is_read = 1 WHERE email = ?
     */
    @Modifying
    @Transactional
    @Query("UPDATE Notification n SET n.isRead = 1 WHERE n.email = :email")
    int markAllAsReadByEmail(@Param("email") String email);

    @Query("SELECT COUNT(n) FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email)) AND (n.isRead IS NULL OR n.isRead = 0)")
    long countUnreadByNormalizedEmail(@Param("email") String email);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("UPDATE Notification n SET n.email = :newEmail WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:oldEmail))")
    int updateEmailByNormalizedEmail(@Param("oldEmail") String oldEmail, @Param("newEmail") String newEmail);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("DELETE FROM Notification n WHERE LOWER(TRIM(n.email)) = LOWER(TRIM(:email))")
    int deleteByNormalizedEmail(@Param("email") String email);
}
