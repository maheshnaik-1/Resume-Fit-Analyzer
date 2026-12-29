package com.resumeanalyzer.service.evidence;

import java.util.List;
import java.util.Objects;

/**
 * Immutable aggregated view of all {@link SkillEvidenceRecord} instances for a single
 * canonical skill. Stronger evidence tiers always take precedence over weaker tiers.
 */
public record AggregatedSkillEvidence(
        String canonicalSkill,
        EvidenceTier strongestTier,
        boolean countsTowardMatch,
        List<SkillEvidenceRecord> records
) {
    public AggregatedSkillEvidence {
        if (canonicalSkill == null || canonicalSkill.isBlank()) {
            throw new IllegalArgumentException("canonicalSkill must not be null or blank");
        }
        Objects.requireNonNull(strongestTier, "strongestTier must not be null");
        Objects.requireNonNull(records, "records must not be null");
        if (records.isEmpty()) {
            throw new IllegalArgumentException("records must not be empty");
        }
        if (countsTowardMatch != strongestTier.countsTowardMatchInParityMode()) {
            throw new IllegalArgumentException(
                    "Contradictory countsTowardMatch=" + countsTowardMatch
                            + " for strongestTier=" + strongestTier
            );
        }
        List<SkillEvidenceRecord> copy = List.copyOf(records);
        EvidenceTier computedStrongest = null;
        for (SkillEvidenceRecord record : copy) {
            Objects.requireNonNull(record, "records must not contain null entries");
            if (!canonicalSkill.equals(record.canonicalSkill())) {
                throw new IllegalArgumentException(
                        "Record canonicalSkill '" + record.canonicalSkill()
                                + "' does not match aggregated canonicalSkill '" + canonicalSkill + "'"
                );
            }
            if (computedStrongest == null || record.evidenceTier().isStrongerThan(computedStrongest)) {
                computedStrongest = record.evidenceTier();
            }
        }
        if (strongestTier != computedStrongest) {
            throw new IllegalArgumentException(
                    "strongestTier=" + strongestTier
                            + " does not match computed strongest tier=" + computedStrongest
            );
        }
        records = copy;
    }

    /**
     * Validates canonical-skill consistency and tier/flag consistency across all records
     * and constructs an immutable {@link AggregatedSkillEvidence} where the strongest tier wins.
     */
    public static AggregatedSkillEvidence fromRecords(String canonicalSkill, List<SkillEvidenceRecord> records) {
        if (canonicalSkill == null || canonicalSkill.isBlank()) {
            throw new IllegalArgumentException("canonicalSkill must not be null or blank");
        }
        if (records == null || records.isEmpty()) {
            throw new IllegalArgumentException("records must not be null or empty");
        }
        List<SkillEvidenceRecord> copy = List.copyOf(records);
        EvidenceTier strongest = null;
        boolean anyQualifies = false;
        for (SkillEvidenceRecord record : copy) {
            Objects.requireNonNull(record, "records must not contain null entries");
            if (!canonicalSkill.equals(record.canonicalSkill())) {
                throw new IllegalArgumentException(
                        "Record canonicalSkill '" + record.canonicalSkill()
                                + "' does not match expected canonicalSkill '" + canonicalSkill + "'"
                );
            }
            if (record.countsTowardMatch() != record.evidenceTier().countsTowardMatchInParityMode()) {
                throw new IllegalArgumentException(
                        "Contradictory countsTowardMatch=" + record.countsTowardMatch()
                                + " for evidenceTier=" + record.evidenceTier()
                );
            }
            if (strongest == null || record.evidenceTier().isStrongerThan(strongest)) {
                strongest = record.evidenceTier();
            }
            if (record.countsTowardMatch()) {
                anyQualifies = true;
            }
        }
        if (anyQualifies != strongest.countsTowardMatchInParityMode()) {
            throw new IllegalStateException(
                    "Aggregated countsTowardMatch=" + anyQualifies
                            + " contradicts strongestTier=" + strongest
            );
        }
        return new AggregatedSkillEvidence(canonicalSkill, strongest, anyQualifies, copy);
    }
}
