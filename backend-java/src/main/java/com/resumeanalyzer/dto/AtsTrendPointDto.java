package com.resumeanalyzer.dto;

public record AtsTrendPointDto(
        Long id,
        String analyzedAt,
        String company,
        String role,
        double atsScore
) {}
