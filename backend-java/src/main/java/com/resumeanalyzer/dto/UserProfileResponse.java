package com.resumeanalyzer.dto;

public record UserProfileResponse(
        Long id,
        String name,
        String email,
        long totalAnalyses,
        long unreadNotifications
) {}
