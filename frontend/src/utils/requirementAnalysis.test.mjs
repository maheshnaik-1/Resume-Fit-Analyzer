import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import test from "node:test";
import {
    sanitizeRequirementAnalysis,
    REQUIREMENT_LEVEL_LABELS,
    REQUIREMENT_STATUS_LABELS,
} from "./requirementAnalysis.js";

test("1. Null, undefined, empty, and legacy payloads return safe empty structure", () => {
    for (const input of [null, undefined, {}, { experience: null, education: "bad" }]) {
        const result = sanitizeRequirementAnalysis(input);
        assert.deepEqual(result.experience, []);
        assert.deepEqual(result.education, []);
        assert.deepEqual(result.certifications, []);
        assert.equal(result.total, 0);
        assert.deepEqual(result.counts, { satisfied: 0, missing: 0, insufficient: 0 });
    }
});

test("2. All requirement levels and comparison statuses map cleanly with accurate counts", () => {
    const raw = {
        experience: [
            {
                category: "EXPERIENCE",
                requirement_label: "3+ years (Java)",
                level: "MANDATORY",
                status: "SATISFIED",
                explanation: "Resume meets the minimum experience requirement.",
                evidence_references: ["4.0 years full-time history"],
            },
        ],
        education: [
            {
                category: "EDUCATION",
                requirement_label: "B.Tech / B.E.",
                level: "UNSPECIFIED",
                status: "MISSING",
                explanation: "Degree not found.",
                evidence_references: [],
            },
        ],
        certifications: [
            {
                category: "CERTIFICATION",
                requirement_label: "AWS Certified Solutions Architect",
                level: "PREFERRED",
                status: "INSUFFICIENT_EVIDENCE",
                explanation: "Listed as planned.",
                evidence_references: ["AWS"],
            },
            {
                category: "CERTIFICATION",
                requirement_label: "PMP",
                level: "NEGATED",
                status: "SATISFIED",
                explanation: "Not required.",
                evidence_references: [],
            },
        ],
    };

    const result = sanitizeRequirementAnalysis(raw);
    assert.equal(result.total, 4);
    assert.deepEqual(result.counts, { satisfied: 2, missing: 1, insufficient: 1 });
    assert.equal(result.experience[0].levelLabel, REQUIREMENT_LEVEL_LABELS.MANDATORY.label);
    assert.equal(result.experience[0].statusLabel, REQUIREMENT_STATUS_LABELS.SATISFIED.label);
    assert.equal(result.education[0].levelLabel, REQUIREMENT_LEVEL_LABELS.UNSPECIFIED.label);
    assert.equal(result.education[0].statusLabel, REQUIREMENT_STATUS_LABELS.MISSING.label);
    assert.equal(result.certifications[0].levelLabel, REQUIREMENT_LEVEL_LABELS.PREFERRED.label);
    assert.equal(result.certifications[0].statusLabel, REQUIREMENT_STATUS_LABELS.INSUFFICIENT_EVIDENCE.label);
    assert.equal(result.certifications[1].levelLabel, REQUIREMENT_LEVEL_LABELS.NEGATED.label);
});

test("3. Extra raw fields are stripped and unapproved enums are skipped", () => {
    const raw = {
        experience: [
            {
                category: "EXPERIENCE",
                requirement_label: "2+ years",
                level: "MANDATORY",
                status: "SATISFIED",
                explanation: "Met.",
                evidence_references: ["2.5 years full-time history", 123, "  "],
                source_clause: "SECRET RAW CLAUSE",
                raw_resume_text: "SHOULD NEVER PASS",
            },
            {
                category: "EXPERIENCE",
                requirement_label: "Bad Status",
                level: "MANDATORY",
                status: "INVENTED",
            },
            {
                category: "EXPERIENCE",
                requirement_label: "Bad Level",
                level: "CRITICAL",
                status: "SATISFIED",
            },
        ],
    };

    const result = sanitizeRequirementAnalysis(raw);
    assert.equal(result.experience.length, 1);
    assert.deepEqual(result.experience[0].evidenceReferences, ["2.5 years full-time history"]);
    assert.equal("source_clause" in result.experience[0], false);
    assert.equal("raw_resume_text" in result.experience[0], false);
});

test("4. ResultsSection renders JobRequirementsPanel using result.requirement_analysis", () => {
    const resultsSectionPath = path.resolve("src/components/ResultsSection.jsx");
    const panelPath = path.resolve("src/components/JobRequirementsPanel.jsx");
    const resultsContent = fs.readFileSync(resultsSectionPath, "utf8");
    const panelContent = fs.readFileSync(panelPath, "utf8");

    assert.match(resultsContent, /import JobRequirementsPanel from "\.\/JobRequirementsPanel"/);
    assert.match(resultsContent, /<JobRequirementsPanel requirementAnalysis=\{result\.requirement_analysis\} \/>/);
    assert.match(panelContent, /No additional experience, education, or certification requirements detected/);
    assert.match(panelContent, /does not affect ATS score/);
});
