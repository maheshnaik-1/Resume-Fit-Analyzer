package com.resumeanalyzer.catalog;

/**
 * Declares the intended matching scope of a {@link SkillAliasRule}.
 * Metadata-only in Phase 3.4a; job-description matching remains canonical-only until a later approved phase.
 */
public enum AliasScope {
    /** Safe for both job-description and resume matching in future phases. */
    BOTH_JD_AND_RESUME,
    /** Resume-side alias or component rule only. */
    RESUME_ONLY,
    /** Informational only; must never satisfy a required job skill. */
    ADVISORY_ONLY
}
