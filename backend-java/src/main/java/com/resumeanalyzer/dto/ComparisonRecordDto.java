package com.resumeanalyzer.dto;

import java.util.List;

public record ComparisonRecordDto(
        Long id,
        String company,
        String role,
        double atsScore,
        String analyzedAt,
        String filename,
        boolean detailsAvailable,
        List<String> jobSkills,
        List<String> matchedSkills,
        List<String> missingSkills,
        List<String> detectedSkills
) {}
