package com.resumeanalyzer.service.requirements;

import java.util.List;
import java.util.Objects;

public record EducationRequirement(
        List<String> acceptedDegrees,
        boolean relevantDegreeAccepted,
        List<String> preferredFields,
        String normalizedLabel,
        RequirementLevel level,
        String sourceClause
) {
    public EducationRequirement {
        acceptedDegrees = acceptedDegrees != null ? List.copyOf(acceptedDegrees) : List.of();
        preferredFields = preferredFields != null ? List.copyOf(preferredFields) : List.of();
        Objects.requireNonNull(normalizedLabel, "normalizedLabel must not be null");
        Objects.requireNonNull(level, "level must not be null");
        sourceClause = ExperienceRequirement.truncate(sourceClause, 140);
    }
}
