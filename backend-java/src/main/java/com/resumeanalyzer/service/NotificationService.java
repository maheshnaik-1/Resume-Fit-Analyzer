package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.NotificationActionResponse;
import com.resumeanalyzer.dto.NotificationDto;
import com.resumeanalyzer.dto.NotificationPageDto;
import com.resumeanalyzer.entity.Notification;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.repository.NotificationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;
import java.util.Locale;

@Service
public class NotificationService {

    public static final int DEFAULT_LIMIT = 10;
    public static final int MAX_LIMIT = 50;
    private static final String NOT_FOUND_MESSAGE = "Notification not found";

    private final NotificationRepository notificationRepository;

    public NotificationService(NotificationRepository notificationRepository) {
        this.notificationRepository = notificationRepository;
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> getNotifications(String email) {
        return getNotifications(email, DEFAULT_LIMIT, 0);
    }

    @Transactional(readOnly = true)
    public List<NotificationDto> getNotifications(String email, int limit, int offset) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail.isEmpty()) {
            return Collections.emptyList();
        }
        int safeLimit = clampLimit(limit);
        int safeOffset = clampOffset(offset);
        return notificationRepository.findPageByNormalizedEmail(normalizedEmail, safeLimit, safeOffset)
                .stream()
                .map(this::toDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public NotificationPageDto getNotificationPage(String email, int limit, int offset) {
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail.isEmpty()) {
            return new NotificationPageDto(Collections.emptyList(), 0L, 0L, false);
        }
        int safeLimit = clampLimit(limit);
        int safeOffset = clampOffset(offset);

        List<NotificationDto> items = notificationRepository
                .findPageByNormalizedEmail(normalizedEmail, safeLimit, safeOffset)
                .stream()
                .map(this::toDto)
                .toList();
        long totalCount = notificationRepository.countByNormalizedEmail(normalizedEmail);
        long unreadCount = notificationRepository.countUnreadByNormalizedEmail(normalizedEmail);
        boolean hasMore = (long) safeOffset + items.size() < totalCount;

        return new NotificationPageDto(items, unreadCount, totalCount, hasMore);
    }

    @Transactional
    public NotificationActionResponse markNotificationsAsRead(String email) {
        String normalizedEmail = normalizeEmail(email);
        long updatedCount = 0L;
        if (!normalizedEmail.isEmpty()) {
            updatedCount = notificationRepository.markAllUnreadAsReadByNormalizedEmail(normalizedEmail);
        }
        return NotificationActionResponse.markedAllRead(updatedCount, 0L);
    }

    @Transactional
    public NotificationActionResponse markOneAsRead(Long notificationId, String ownerEmail) {
        Notification notification = findOwnedOrThrow404(notificationId, ownerEmail);
        if (notification.getIsRead() == null || notification.getIsRead() == 0) {
            notification.setIsRead(1);
            notificationRepository.saveAndFlush(notification);
        }
        long unreadCount = notificationRepository.countUnreadByNormalizedEmail(normalizeEmail(ownerEmail));
        return NotificationActionResponse.markedOneRead(notification.getId(), unreadCount);
    }

    @Transactional
    public NotificationActionResponse deleteOne(Long notificationId, String ownerEmail) {
        Notification notification = findOwnedOrThrow404(notificationId, ownerEmail);
        notificationRepository.delete(notification);
        notificationRepository.flush();
        long unreadCount = notificationRepository.countUnreadByNormalizedEmail(normalizeEmail(ownerEmail));
        return NotificationActionResponse.deletedOne(notificationId, unreadCount);
    }

    @Transactional
    public NotificationActionResponse clearAll(String email) {
        String normalizedEmail = normalizeEmail(email);
        long deletedCount = 0L;
        if (!normalizedEmail.isEmpty()) {
            deletedCount = notificationRepository.deleteByNormalizedEmail(normalizedEmail);
        }
        return NotificationActionResponse.clearedAll(deletedCount);
    }

    /**
     * Saves a notification idempotently when linked to a historyId.
     * Uses SQLite INSERT OR IGNORE backed by the partial unique index
     * on (LOWER(TRIM(email)), history_id, type) WHERE history_id IS NOT NULL
     * so concurrent duplicate inserts never create duplicates or poison the Hibernate session.
     */
    @Transactional
    public boolean saveNotificationIfAbsent(Notification notification) {
        if (notification == null) {
            return false;
        }
        String normalizedEmail = normalizeEmail(notification.getEmail());
        notification.setEmail(normalizedEmail);

        if (notification.getHistoryId() != null) {
            int inserted = notificationRepository.insertIgnore(
                    normalizedEmail,
                    notification.getMessage(),
                    notification.getType(),
                    notification.getIsRead() != null ? notification.getIsRead() : 0,
                    notification.getCreatedAt(),
                    notification.getHistoryId()
            );
            return inserted > 0;
        }

        notificationRepository.saveAndFlush(notification);
        return true;
    }

    private Notification findOwnedOrThrow404(Long notificationId, String ownerEmail) {
        if (notificationId == null) {
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }
        String normalizedOwner = normalizeEmail(ownerEmail);
        if (normalizedOwner.isEmpty()) {
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }
        Notification notification = notificationRepository.findById(notificationId)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
        if (!normalizedOwner.equals(normalizeEmail(notification.getEmail()))) {
            // Consistent 404 prevents disclosing whether another user's notification ID exists.
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }
        return notification;
    }

    private NotificationDto toDto(Notification n) {
        return new NotificationDto(
                n.getId(),
                n.getMessage(),
                n.getType(),
                n.getCreatedAt(),
                n.getIsRead() != null ? n.getIsRead() : 0,
                n.getHistoryId()
        );
    }

    private int clampLimit(int limit) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT + ".");
        }
        return limit;
    }

    private int clampOffset(int offset) {
        if (offset < 0) {
            throw new IllegalArgumentException("offset must be 0 or greater.");
        }
        return offset;
    }

    private String normalizeEmail(String email) {
        return email != null ? email.trim().toLowerCase(Locale.ROOT) : "";
    }
}
