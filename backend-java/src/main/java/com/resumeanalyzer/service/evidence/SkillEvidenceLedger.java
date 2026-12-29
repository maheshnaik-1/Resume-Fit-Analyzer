package com.resumeanalyzer.service.evidence;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Immutable internal ledger of all {@link SkillEvidenceRecord} instances produced
 * while inspecting a resume. Provides read-only access by skill, tier, and qualifying status.
 */
public final class SkillEvidenceLedger {

    private static final SkillEvidenceLedger EMPTY = new SkillEvidenceLedger(List.of());

    private final List<SkillEvidenceRecord> records;
    private final Map<String, AggregatedSkillEvidence> bySkill;
    private final List<String> qualifyingSkills;

    public SkillEvidenceLedger(List<SkillEvidenceRecord> records) {
        this.records = records != null ? List.copyOf(records) : List.of();
        Map<String, List<SkillEvidenceRecord>> grouped = new TreeMap<>();
        for (SkillEvidenceRecord record : this.records) {
            grouped.computeIfAbsent(record.canonicalSkill(), k -> new ArrayList<>()).add(record);
        }
        Map<String, AggregatedSkillEvidence> aggregated = new TreeMap<>();
        List<String> qualifying = new ArrayList<>();
        for (Map.Entry<String, List<SkillEvidenceRecord>> entry : grouped.entrySet()) {
            AggregatedSkillEvidence agg = AggregatedSkillEvidence.fromRecords(entry.getKey(), entry.getValue());
            aggregated.put(entry.getKey(), agg);
            if (agg.countsTowardMatch()) {
                qualifying.add(entry.getKey());
            }
        }
        this.bySkill = Collections.unmodifiableMap(aggregated);
        this.qualifyingSkills = List.copyOf(qualifying);
    }

    public static SkillEvidenceLedger empty() {
        return EMPTY;
    }

    public List<SkillEvidenceRecord> records() {
        return records;
    }

    public Map<String, AggregatedSkillEvidence> bySkill() {
        return bySkill;
    }

    /**
     * Sorted unique canonical skills with at least one qualifying evidence record.
     */
    public List<String> getQualifyingSkills() {
        return qualifyingSkills;
    }

    public List<SkillEvidenceRecord> getRecordsForSkill(String canonicalSkill) {
        if (canonicalSkill == null) {
            return List.of();
        }
        AggregatedSkillEvidence agg = bySkill.get(canonicalSkill);
        return agg != null ? agg.records() : List.of();
    }

    public List<SkillEvidenceRecord> getRecordsByTier(EvidenceTier tier) {
        if (tier == null) {
            return List.of();
        }
        return records.stream()
                .filter(r -> r.evidenceTier() == tier)
                .toList();
    }
}
