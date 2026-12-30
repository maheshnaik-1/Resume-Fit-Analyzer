export const REQUIREMENT_LEVEL_LABELS = Object.freeze({
    MANDATORY: { label: "Mandatory", tone: "mandatory" },
    PREFERRED: { label: "Preferred", tone: "preferred" },
    UNSPECIFIED: { label: "Unspecified", tone: "muted" },
    NEGATED: { label: "Not Required", tone: "muted" },
});

export const REQUIREMENT_STATUS_LABELS = Object.freeze({
    SATISFIED: { label: "Satisfied", tone: "success" },
    MISSING: { label: "Missing", tone: "danger" },
    INSUFFICIENT_EVIDENCE: { label: "Insufficient Evidence", tone: "warning" },
});

export const REQUIREMENT_CATEGORY_LABELS = Object.freeze({
    EXPERIENCE: "Experience",
    EDUCATION: "Education",
    CERTIFICATION: "Certifications",
});

function sanitizeCategoryList(rawList, expectedCategory) {
    if (!Array.isArray(rawList) || rawList.length === 0) {
        return [];
    }

    const sanitized = [];
    for (const item of rawList) {
        if (!item || typeof item !== "object") {
            continue;
        }
        const requirementLabel =
            typeof item.requirement_label === "string"
                ? item.requirement_label.trim()
                : "";
        const levelKey =
            typeof item.level === "string" ? item.level.trim() : "";
        const statusKey =
            typeof item.status === "string" ? item.status.trim() : "";
        if (
            !requirementLabel ||
            !(levelKey in REQUIREMENT_LEVEL_LABELS) ||
            !(statusKey in REQUIREMENT_STATUS_LABELS)
        ) {
            continue;
        }

        const categoryKey =
            typeof item.category === "string" &&
            item.category in REQUIREMENT_CATEGORY_LABELS
                ? item.category
                : expectedCategory;

        const explanation =
            typeof item.explanation === "string" ? item.explanation.trim() : "";

        const evidenceReferences = Array.isArray(item.evidence_references)
            ? item.evidence_references
                  .filter((ref) => typeof ref === "string" && ref.trim().length > 0)
                  .map((ref) => ref.trim())
            : [];

        sanitized.push({
            category: categoryKey,
            requirementLabel,
            level: levelKey,
            levelLabel: REQUIREMENT_LEVEL_LABELS[levelKey].label,
            levelTone: REQUIREMENT_LEVEL_LABELS[levelKey].tone,
            status: statusKey,
            statusLabel: REQUIREMENT_STATUS_LABELS[statusKey].label,
            statusTone: REQUIREMENT_STATUS_LABELS[statusKey].tone,
            explanation,
            evidenceReferences,
        });
    }

    return sanitized;
}

/**
 * Projects incoming optional `requirement_analysis` payloads onto approved fields only.
 * Safely handles null, undefined, and legacy historical records without requirement data.
 */
export function sanitizeRequirementAnalysis(raw) {
    const safeRaw = raw && typeof raw === "object" ? raw : {};
    const experience = sanitizeCategoryList(safeRaw.experience, "EXPERIENCE");
    const education = sanitizeCategoryList(safeRaw.education, "EDUCATION");
    const certifications = sanitizeCategoryList(
        safeRaw.certifications,
        "CERTIFICATION"
    );

    const all = [...experience, ...education, ...certifications];
    const counts = {
        satisfied: all.filter((item) => item.status === "SATISFIED").length,
        missing: all.filter((item) => item.status === "MISSING").length,
        insufficient: all.filter(
            (item) => item.status === "INSUFFICIENT_EVIDENCE"
        ).length,
    };

    return {
        experience,
        education,
        certifications,
        total: all.length,
        counts,
    };
}
