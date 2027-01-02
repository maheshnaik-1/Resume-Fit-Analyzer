export const EVIDENCE_CATEGORY_LABELS = Object.freeze({
    STRONG: { label: "Strong", tone: "success" },
    MODERATE: { label: "Moderate", tone: "muted" },
    WEAK: { label: "Weak", tone: "muted" },
    INSUFFICIENT: { label: "Insufficient", tone: "warning" },
    NEGATED: { label: "Negated", tone: "danger" },
    THIRD_PARTY: { label: "Third Party", tone: "danger" },
});

export const EVIDENCE_TIER_LABELS = Object.freeze({
    DEMONSTRATED: { label: "Demonstrated", tone: "success" },
    DECLARED_SKILL: { label: "Declared Skill", tone: "success" },
    COURSEWORK_ONLY: { label: "Coursework", tone: "warning" },
    CERTIFICATION_MENTION: { label: "Certification Mention", tone: "muted" },
    AMBIGUOUS_HOLD: { label: "Ambiguous Hold", tone: "warning" },
    KEYWORD_ONLY: { label: "Keyword Only", tone: "muted" },
    OBJECTIVE_ONLY: { label: "Objective Only", tone: "muted" },
    ASPIRATIONAL: { label: "Aspirational", tone: "danger" },
    EXCLUDED_OWNERSHIP: { label: "Excluded Ownership", tone: "danger" },
});

export const SOURCE_SECTION_LABELS = Object.freeze({
    SKILLS: "Skills",
    PROJECTS: "Projects",
    EXPERIENCE: "Experience",
    SUMMARY: "Summary",
    HEADER: "Header",
    EDUCATION: "Education",
    CERTIFICATIONS: "Certifications",
    UNSTRUCTURED: "Unstructured",
    OTHER: "Other",
});

export const REASON_CODE_LABELS = Object.freeze({
    SKILLS_SECTION: "Skills section",
    TECH_STACK_LINE: "Tech stack line",
    COLON_METADATA: "Structured metadata",
    PIPE_SEGMENT: "Stack segment",
    PARENTHESIZED_LIST: "Parenthesized list",
    ACTION_CLAUSE: "Action statement",
    KEYWORD_LABEL: "Keyword label",
    SUMMARY_SKILL_LINE: "Summary skills line",
    SUMMARY_USAGE_CLAUSE: "Summary usage statement",
    RELEVANT_COURSEWORK: "Relevant coursework",
    CERTIFICATIONS_SECTION: "Certifications section",
    EXPLICIT_SKILL_LABEL: "Explicit skill label",
    PROFICIENCY_CLAUSE: "Proficiency statement",
    CONCISE_SKILL_LIST: "Concise skill list",
    ORG_OWNERSHIP: "Organization context",
    TEAM_OWNERSHIP: "Team context",
    NEGATED_EXPERIENCE: "Negated experience",
    INCIDENTAL_MENTION: "Incidental mention",
    INLINE_CERT: "Certification title",
    DEMONSTRATED_EVIDENCE: "Demonstrated evidence",
    DECLARED_EVIDENCE: "Declared evidence",
    AMBIGUOUS_CONTEXT: "Ambiguous context",
    OBJECTIVE_STATEMENT: "Objective statement",
    NON_PERSONAL_OWNERSHIP: "Non-personal ownership",
});

/**
 * Projects incoming optional evidence entries strictly onto approved sanitized fields.
 * Unknown extra properties (for example raw excerpts or internal metadata) are discarded.
 */
export function sanitizeEvidenceItems(rawEvidence) {
    if (!Array.isArray(rawEvidence) || rawEvidence.length === 0) {
        return [];
    }

    const sanitized = [];
    for (const item of rawEvidence) {
        if (!item || typeof item !== "object") {
            continue;
        }
        const canonicalSkill =
            typeof item.canonical_skill === "string"
                ? item.canonical_skill.trim()
                : "";
        const tierKey =
            typeof item.evidence_tier === "string"
                ? item.evidence_tier.trim()
                : "";
        if (!canonicalSkill || !(tierKey in EVIDENCE_TIER_LABELS)) {
            continue;
        }

        const sectionKey =
            typeof item.source_section === "string" &&
            item.source_section in SOURCE_SECTION_LABELS
                ? item.source_section
                : "OTHER";

        const reasonKey =
            typeof item.reason_code === "string" &&
            item.reason_code in REASON_CODE_LABELS
                ? item.reason_code
                : "";

        const countsTowardMatch = Boolean(item.counts_toward_match);
        const explanation =
            typeof item.explanation === "string" ? item.explanation.trim() : "";

        // Optional deterministic category (absent or null on older payloads stays null).
        // Any present but unknown/malformed value falls back conservatively to INSUFFICIENT.
        let evidenceCategory = null;
        let categoryLabel = null;
        let categoryTone = null;
        if (item.evidence_category !== undefined && item.evidence_category !== null) {
            const rawCategory =
                typeof item.evidence_category === "string"
                    ? item.evidence_category.trim()
                    : "";
            if (rawCategory && Object.hasOwn(EVIDENCE_CATEGORY_LABELS, rawCategory)) {
                evidenceCategory = rawCategory;
                categoryLabel = EVIDENCE_CATEGORY_LABELS[rawCategory].label;
                categoryTone = EVIDENCE_CATEGORY_LABELS[rawCategory].tone;
            } else {
                evidenceCategory = "INSUFFICIENT";
                categoryLabel = EVIDENCE_CATEGORY_LABELS.INSUFFICIENT.label;
                categoryTone = EVIDENCE_CATEGORY_LABELS.INSUFFICIENT.tone;
            }
        }

        sanitized.push({
            canonicalSkill,
            evidenceTier: tierKey,
            tierLabel: EVIDENCE_TIER_LABELS[tierKey].label,
            tierTone: EVIDENCE_TIER_LABELS[tierKey].tone,
            evidenceCategory,
            categoryLabel,
            categoryTone,
            sourceSection: SOURCE_SECTION_LABELS[sectionKey],
            countsTowardMatch,
            reasonLabel: reasonKey ? REASON_CODE_LABELS[reasonKey] : "Other",
            explanation,
        });
    }

    return sanitized;
}
