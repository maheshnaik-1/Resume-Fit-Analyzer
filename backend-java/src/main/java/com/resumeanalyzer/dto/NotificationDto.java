package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Objects;

public class NotificationDto {

    private Long id;
    private String message;
    private String type;

    @JsonProperty("created_at")
    private String createdAt;

    @JsonProperty("is_read")
    private Integer isRead;

    @JsonProperty("history_id")
    private Long historyId;

    public NotificationDto() {
    }

    public NotificationDto(String message, String type, String createdAt, Integer isRead) {
        this(null, message, type, createdAt, isRead, null);
    }

    public NotificationDto(Long id, String message, String type, String createdAt, Integer isRead, Long historyId) {
        this.id = id;
        this.message = message;
        this.type = type;
        this.createdAt = createdAt;
        this.isRead = isRead;
        this.historyId = historyId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public String getType() {
        return type;
    }

    public void setType(String type) {
        this.type = type;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(String createdAt) {
        this.createdAt = createdAt;
    }

    public Integer getIsRead() {
        return isRead;
    }

    public void setIsRead(Integer isRead) {
        this.isRead = isRead;
    }

    public Long getHistoryId() {
        return historyId;
    }

    public void setHistoryId(Long historyId) {
        this.historyId = historyId;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (o == null || getClass() != o.getClass()) return false;
        NotificationDto that = (NotificationDto) o;
        return Objects.equals(id, that.id) &&
                Objects.equals(message, that.message) &&
                Objects.equals(type, that.type) &&
                Objects.equals(createdAt, that.createdAt) &&
                Objects.equals(isRead, that.isRead) &&
                Objects.equals(historyId, that.historyId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(id, message, type, createdAt, isRead, historyId);
    }

    @Override
    public String toString() {
        return "NotificationDto{" +
                "id=" + id +
                ", message='" + message + '\'' +
                ", type='" + type + '\'' +
                ", createdAt='" + createdAt + '\'' +
                ", isRead=" + isRead +
                ", historyId=" + historyId +
                '}';
    }
}
