package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record NotificationActionResponse(
        String message,
        Long id,
        @JsonProperty("is_read") Integer isRead,
        @JsonProperty("updated_count") Long updatedCount,
        @JsonProperty("deleted_count") Long deletedCount,
        @JsonProperty("unread_count") long unreadCount
) {
    public static NotificationActionResponse markedOneRead(Long id, long unreadCount) {
        return new NotificationActionResponse("Notification marked as read", id, 1, null, null, unreadCount);
    }

    public static NotificationActionResponse markedAllRead(long updatedCount, long unreadCount) {
        return new NotificationActionResponse("Notifications marked as read", null, null, updatedCount, null, unreadCount);
    }

    public static NotificationActionResponse deletedOne(Long id, long unreadCount) {
        return new NotificationActionResponse("Notification deleted", id, null, null, 1L, unreadCount);
    }

    public static NotificationActionResponse clearedAll(long deletedCount) {
        return new NotificationActionResponse("All notifications cleared", null, null, null, deletedCount, 0L);
    }
}
