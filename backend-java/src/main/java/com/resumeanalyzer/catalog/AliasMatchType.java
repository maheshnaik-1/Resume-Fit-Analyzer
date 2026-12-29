package com.resumeanalyzer.catalog;

/**
 * Classifies how an alias string relates to its canonical skill.
 * Metadata-only classification in Phase 3.4a; existing matching behavior is unchanged.
 */
public enum AliasMatchType {
    /** Canonical skill name or trivial casing/punctuation variant. */
    EXACT,
    /** Unambiguous synonym or industry-standard acronym. */
    EXACT_SYNONYM,
    /** Narrow sub-service, library, or board that implies the parent canonical skill. */
    IMPLIED_BY_COMPONENT,
    /** Existing broad or overloaded alias retained for V2.0 compatibility and flagged for future review. */
    AMBIGUOUS_CONSERVATIVE
}
