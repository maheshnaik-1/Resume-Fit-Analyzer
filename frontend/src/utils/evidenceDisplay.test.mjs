import test from "node:test";
import assert from "node:assert/strict";
import {
    EVIDENCE_TIER_LABELS,
    REASON_CODE_LABELS,
    SOURCE_SECTION_LABELS,
    sanitizeEvidenceItems,
} from "./evidenceDisplay.js";

test("1. Missing, null, or empty evidence returns empty array", () => {
    assert.deepEqual(sanitizeEvidenceItems(undefined), []);
    assert.deepEqual(sanitizeEvidenceItems(null), []);
    assert.deepEqual(sanitizeEvidenceItems("invalid"), []);
    assert.deepEqual(sanitizeEvidenceItems([]), []);
});

test("2. All 9 evidence tiers have approved display labels and tones", () => {
    const tiers = [
        "DEMONSTRATED",
        "DECLARED_SKILL",
        "COURSEWORK_ONLY",
        "CERTIFICATION_MENTION",
        "AMBIGUOUS_HOLD",
        "KEYWORD_ONLY",
        "OBJECTIVE_ONLY",
        "ASPIRATIONAL",
        "EXCLUDED_OWNERSHIP",
    ];

    const input = tiers.map((tier) => ({
        canonical_skill: "Java",
        evidence_tier: tier,
        source_section: "PROJECTS",
        counts_toward_match:
            tier === "DEMONSTRATED" ||
            tier === "DECLARED_SKILL" ||
            tier === "COURSEWORK_ONLY",
        reason_code: "ACTION_CLAUSE",
        explanation: "Fixed template.",
    }));

    const result = sanitizeEvidenceItems(input);
    assert.equal(result.length, 9);
    assert.deepEqual(
        result.map((r) => r.evidenceTier),
        tiers
    );
    for (const item of result) {
        assert.ok(EVIDENCE_TIER_LABELS[item.evidenceTier]);
        assert.ok(item.tierLabel.length > 0);
        assert.ok(item.tierTone.length > 0);
    }
});

test("3. Extra raw excerpt or internal fields are stripped completely", () => {
    const result = sanitizeEvidenceItems([
        {
            canonical_skill: "AWS",
            evidence_tier: "EXCLUDED_OWNERSHIP",
            source_section: "EXPERIENCE",
            counts_toward_match: false,
            reason_code: "ORG_OWNERSHIP",
            explanation: "Mentioned in an organization-level context rather than personal work; not counted toward match.",
            source_line: "SECRET_CANARY_LINE",
            matched_text: "SECRET_MATCHED",
            alias_rule: "SECRET_RULE",
            guard_rule_id: "SECRET_GUARD",
        },
    ]);

    assert.equal(result.length, 1);
    const serialized = JSON.stringify(result);
    assert.equal(serialized.includes("SECRET_CANARY_LINE"), false);
    assert.equal(serialized.includes("SECRET_MATCHED"), false);
    assert.equal(serialized.includes("SECRET_RULE"), false);
    assert.equal(serialized.includes("SECRET_GUARD"), false);
    assert.equal(result[0].sourceSection, SOURCE_SECTION_LABELS.EXPERIENCE);
    assert.equal(result[0].reasonLabel, REASON_CODE_LABELS.ORG_OWNERSHIP);
});

test("4. Unapproved tiers are skipped and unknown section/reason codes sanitize safely", () => {
    const result = sanitizeEvidenceItems([
        {
            canonical_skill: "Docker",
            evidence_tier: "UNAPPROVED_TIER",
            source_section: "PROJECTS",
            counts_toward_match: true,
            reason_code: "ACTION_CLAUSE",
            explanation: "Should be dropped.",
        },
        {
            canonical_skill: "SQL",
            evidence_tier: "DECLARED_SKILL",
            source_section: "SECRET_SECTION",
            counts_toward_match: true,
            reason_code: "SECRET_REASON",
            explanation: "Explicitly declared as a skill in the resume.",
        },
    ]);

    assert.equal(result.length, 1);
    assert.equal(result[0].canonicalSkill, "SQL");
    assert.equal(result[0].sourceSection, "Other");
    assert.equal(result[0].reasonLabel, "Other");
});
