package com.resumeanalyzer.service.requirements;

import java.util.Objects;

public record ExperienceRequirement(
        Integer minYears,
        Integer maxYears,
        boolean fresher,
        String normalizedLabel,
        String domain,
        RequirementLevel level,
        String sourceClause
) {
    public ExperienceRequirement(
            Integer minYears,
            Integer maxYears,
            boolean fresher,
            String normalizedLabel,
            RequirementLevel level,
            String sourceClause
    ) {
        this(minYears, maxYears, fresher, normalizedLabel, null, level, sourceClause);
    }

    public ExperienceRequirement {
        if (minYears != null && minYears < 0) {
            throw new IllegalArgumentException("minYears must be non-negative");
        }
        if (maxYears != null && maxYears < 0) {
            throw new IllegalArgumentException("maxYears must be non-negative");
        }
        if (minYears != null && maxYears != null && maxYears < minYears) {
            throw new IllegalArgumentException("maxYears must be >= minYears");
        }
        Objects.requireNonNull(normalizedLabel, "normalizedLabel must not be null");
        domain = (domain == null || domain.isBlank()) ? null : domain.trim();
        Objects.requireNonNull(level, "level must not be null");
        sourceClause = truncate(sourceClause, 140);
    }

    static String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        String trimmed = value.trim();
        if (trimmed.length() <= maxLen) {
            return trimmed;
        }
        int end = maxLen;
        if (Character.isHighSurrogate(trimmed.charAt(end - 1))) {
            end--;
        }
        return trimmed.substring(0, end);
    }
}
