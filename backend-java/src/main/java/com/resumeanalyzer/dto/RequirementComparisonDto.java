package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

/**
 * Privacy-safe comparison result for a single non-skill job requirement
 * (experience, education, or certification).
 * <p>
 * Intentionally omits raw resume text and original source clauses.
 */
public record RequirementComparisonDto(
        String category,
        @JsonProperty("requirement_label") String requirementLabel,
        String level,
        String status,
        String explanation,
        @JsonProperty("evidence_references") List<String> evidenceReferences
) {
    public RequirementComparisonDto {
        evidenceReferences = evidenceReferences != null ? List.copyOf(evidenceReferences) : List.of();
    }
}
