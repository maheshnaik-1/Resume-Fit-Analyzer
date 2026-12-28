package com.resumeanalyzer.dto;

public record CompanyStatDto(
        String company,
        long count,
        double averageScore,
        double highestScore,
        double latestScore
) {}
