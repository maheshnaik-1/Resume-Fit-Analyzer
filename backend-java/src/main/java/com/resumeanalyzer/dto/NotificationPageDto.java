package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

public record NotificationPageDto(
        List<NotificationDto> items,
        @JsonProperty("unread_count") long unreadCount,
        @JsonProperty("total_count") long totalCount,
        @JsonProperty("has_more") boolean hasMore
) {
}
