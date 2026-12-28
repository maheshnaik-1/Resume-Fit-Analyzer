package com.resumeanalyzer.dto;

public record RoleStatDto(
        String role,
        long count,
        double averageScore,
        double highestScore,
        double latestScore
) {}
