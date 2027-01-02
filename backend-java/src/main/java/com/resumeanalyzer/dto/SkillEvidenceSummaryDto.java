package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Privacy-safe, transient summary of how a canonical skill was evidenced or excluded
 * during deterministic resume analysis.
 * <p>
 * Intentionally omits {@code matchedText}, {@code sourceLine}, {@code aliasRule},
 * {@code guardRuleId}, regular expressions, and internal diagnostics.
 */
public record SkillEvidenceSummaryDto(
        @JsonProperty("canonical_skill") String canonicalSkill,
        @JsonProperty("evidence_tier") String evidenceTier,
        @JsonProperty("source_section") String sourceSection,
        @JsonProperty("counts_toward_match") boolean countsTowardMatch,
        @JsonProperty("reason_code") String reasonCode,
        String explanation,
        @JsonProperty("evidence_category") String evidenceCategory
) {
    /**
     * Backward-compatible 6-arg constructor for callers constructing summaries without
     * an explicit deterministic {@code evidenceCategory}.
     */
    public SkillEvidenceSummaryDto(
            String canonicalSkill,
            String evidenceTier,
            String sourceSection,
            boolean countsTowardMatch,
            String reasonCode,
            String explanation
    ) {
        this(canonicalSkill, evidenceTier, sourceSection, countsTowardMatch, reasonCode, explanation, null);
    }
}
