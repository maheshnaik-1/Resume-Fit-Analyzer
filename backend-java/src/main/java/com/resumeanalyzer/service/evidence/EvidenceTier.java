package com.resumeanalyzer.service.evidence;

/**
 * Deterministic evidence-strength tiers for resume skill mentions.
 * <p>
 * Lower {@link #priority()} values indicate stronger evidence. In Phase 3.4c-1
 * parity mode, only {@link #DEMONSTRATED}, {@link #DECLARED_SKILL}, and
 * {@link #COURSEWORK_ONLY} qualify toward {@code detectedSkills}.
 */
public enum EvidenceTier {
    DEMONSTRATED(1, true),
    DECLARED_SKILL(2, true),
    COURSEWORK_ONLY(3, true),
    CERTIFICATION_MENTION(4, false),
    AMBIGUOUS_HOLD(5, false),
    KEYWORD_ONLY(6, false),
    OBJECTIVE_ONLY(7, false),
    ASPIRATIONAL(8, false),
    EXCLUDED_OWNERSHIP(9, false);

    private final int priority;
    private final boolean qualifiesInParityMode;

    EvidenceTier(int priority, boolean qualifiesInParityMode) {
        this.priority = priority;
        this.qualifiesInParityMode = qualifiesInParityMode;
    }

    public int priority() {
        return priority;
    }

    public boolean countsTowardMatchInParityMode() {
        return qualifiesInParityMode;
    }

    public boolean isStrongerThan(EvidenceTier other) {
        if (other == null) {
            return true;
        }
        return this.priority < other.priority;
    }
}
