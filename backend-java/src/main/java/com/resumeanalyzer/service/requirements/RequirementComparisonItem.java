package com.resumeanalyzer.service.requirements;

import java.util.List;
import java.util.Objects;

public record RequirementComparisonItem(
        RequirementCategory category,
        String requirementLabel,
        RequirementLevel level,
        RequirementMatchStatus status,
        String explanation,
        List<String> evidenceReferences
) {
    public RequirementComparisonItem {
        Objects.requireNonNull(category, "category must not be null");
        Objects.requireNonNull(requirementLabel, "requirementLabel must not be null");
        Objects.requireNonNull(level, "level must not be null");
        Objects.requireNonNull(status, "status must not be null");
        Objects.requireNonNull(explanation, "explanation must not be null");
        evidenceReferences = evidenceReferences != null ? List.copyOf(evidenceReferences) : List.of();
    }
}
