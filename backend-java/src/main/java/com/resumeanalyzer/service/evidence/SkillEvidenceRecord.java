package com.resumeanalyzer.service.evidence;

import com.resumeanalyzer.catalog.SkillAliasRule;

import java.util.Objects;

/**
 * Immutable internal provenance record for a single skill mention detected or excluded
 * during deterministic resume analysis.
 * <p>
 * {@code sourceLine} is safely truncated to {@value #MAX_SOURCE_LINE_LENGTH} characters
 * (without splitting UTF-16 surrogate pairs) while {@code matchedText} is always preserved verbatim.
 * Snippets remain strictly in memory and are never logged or persisted.
 */
public record SkillEvidenceRecord(
        String canonicalSkill,
        String matchedText,
        String sourceSection,
        String sourceLine,
        EvidenceTier evidenceTier,
        String reasonCode,
        SkillAliasRule aliasRule,
        boolean countsTowardMatch,
        String catalogVersion
) {
    public static final int MAX_SOURCE_LINE_LENGTH = 140;

    public SkillEvidenceRecord {
        if (canonicalSkill == null || canonicalSkill.isBlank()) {
            throw new IllegalArgumentException("canonicalSkill must not be null or blank");
        }
        if (matchedText == null || matchedText.isEmpty()) {
            throw new IllegalArgumentException("matchedText must not be null or empty");
        }
        if (sourceSection == null || sourceSection.isBlank()) {
            throw new IllegalArgumentException("sourceSection must not be null or blank");
        }
        if (sourceLine == null || sourceLine.isBlank()) {
            throw new IllegalArgumentException("sourceLine must not be null or blank");
        }
        Objects.requireNonNull(evidenceTier, "evidenceTier must not be null");
        if (catalogVersion == null || catalogVersion.isBlank()) {
            throw new IllegalArgumentException("catalogVersion must not be null or blank");
        }
        if (countsTowardMatch != evidenceTier.countsTowardMatchInParityMode()) {
            throw new IllegalArgumentException(
                    "Contradictory countsTowardMatch=" + countsTowardMatch
                            + " for evidenceTier=" + evidenceTier
            );
        }
        sourceLine = truncateSafely(sourceLine.trim(), MAX_SOURCE_LINE_LENGTH);
    }

    static String truncateSafely(String input, int maxLength) {
        if (input.length() <= maxLength) {
            return input;
        }
        int end = maxLength;
        if (Character.isHighSurrogate(input.charAt(end - 1))) {
            end -= 1;
        }
        return input.substring(0, end);
    }
}
