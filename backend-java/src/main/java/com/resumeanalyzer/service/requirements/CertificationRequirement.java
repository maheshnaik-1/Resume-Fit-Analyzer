package com.resumeanalyzer.service.requirements;

import java.util.Objects;

public record CertificationRequirement(
        String certificationName,
        String normalizedKey,
        RequirementLevel level,
        String sourceClause
) {
    public CertificationRequirement {
        Objects.requireNonNull(certificationName, "certificationName must not be null");
        Objects.requireNonNull(normalizedKey, "normalizedKey must not be null");
        Objects.requireNonNull(level, "level must not be null");
        sourceClause = ExperienceRequirement.truncate(sourceClause, 140);
    }
}
