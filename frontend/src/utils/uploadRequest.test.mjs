import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
    MAX_UPLOAD_BYTES,
    buildUploadFormData,
    validateUploadSelection,
} from "./uploadRequest.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const srcRoot = path.resolve(__dirname, "..");

test("1. Default upload request omits includeEvidence and preserves exact 4 fields", () => {
    const file = new Blob(["%PDF-1.4"], { type: "application/pdf" });
    const formData = buildUploadFormData({
        file,
        jobDescription: "Java Spring Boot",
        company: "Google",
        role: "Java Developer",
    });

    assert.deepEqual([...formData.keys()], [
        "file",
        "job_description",
        "company",
        "role",
    ]);
    assert.equal(formData.has("includeEvidence"), false);
    assert.equal(formData.get("job_description"), "Java Spring Boot");
    assert.equal(formData.get("company"), "Google");
    assert.equal(formData.get("role"), "Java Developer");
});

test("2. Unchecked (includeEvidence=false) preserves exact existing upload request", () => {
    const file = new Blob(["%PDF-1.4"], { type: "application/pdf" });
    const formData = buildUploadFormData({
        file,
        jobDescription: "React SQL",
        company: "Meta",
        role: "Frontend Developer",
        includeEvidence: false,
    });

    assert.deepEqual([...formData.keys()], [
        "file",
        "job_description",
        "company",
        "role",
    ]);
    assert.equal(formData.has("includeEvidence"), false);
});

test("3. Checked (includeEvidence=true) appends includeEvidence='true' with existing fields", () => {
    const file = new Blob(["%PDF-1.4"], { type: "application/pdf" });
    const formData = buildUploadFormData({
        file,
        jobDescription: "Java SQL",
        company: "Amazon",
        role: "Backend Engineer",
        includeEvidence: true,
    });

    assert.deepEqual([...formData.keys()], [
        "file",
        "job_description",
        "company",
        "role",
        "includeEvidence",
    ]);
    assert.equal(formData.get("includeEvidence"), "true");
    assert.equal(formData.get("job_description"), "Java SQL");
    assert.equal(formData.get("company"), "Amazon");
    assert.equal(formData.get("role"), "Backend Engineer");
});

test("4. Non-boolean truthy values do not opt in silently", () => {
    const file = new Blob(["%PDF-1.4"], { type: "application/pdf" });
    for (const value of ["true", "yes", 1, {}, []]) {
        const formData = buildUploadFormData({
            file,
            jobDescription: "",
            company: "Google",
            role: "Developer",
            includeEvidence: value,
        });
        assert.equal(formData.has("includeEvidence"), false);
    }
});

test("5. UI integration keeps checkbox unchecked by default, unpersisted, and panel collapsed", () => {
    const dashboardSrc = fs.readFileSync(path.join(srcRoot, "pages", "Dashboard.jsx"), "utf8");
    const bodySrc = fs.readFileSync(path.join(srcRoot, "components", "DashboardBody.jsx"), "utf8");
    const hookSrc = fs.readFileSync(path.join(srcRoot, "hooks", "useResumeAnalysis.js"), "utf8");
    const panelSrc = fs.readFileSync(path.join(srcRoot, "components", "SkillEvidencePanel.jsx"), "utf8");

    assert.match(dashboardSrc, /const\s+\[includeEvidence,\s*setIncludeEvidence\]\s*=\s*useState\(false\)/);
    assert.doesNotMatch(dashboardSrc, /localStorage\.[^;]*includeEvidence/i);
    assert.doesNotMatch(dashboardSrc, /sessionStorage\.[^;]*includeEvidence/i);
    assert.match(dashboardSrc, /setIncludeEvidence\(false\)/);

    assert.match(bodySrc, /type="checkbox"/);
    assert.match(bodySrc, /Show skill evidence/);
    assert.match(bodySrc, /supported by resume sections/i);
    assert.match(bodySrc, /aria-describedby=/);

    assert.match(hookSrc, /buildUploadFormData\(/);
    assert.match(panelSrc, /const\s+\[expanded,\s*setExpanded\]\s*=\s*useState\(false\)/);
});

test("6. validateUploadSelection enforces file type, size, binary payload, and required fields", () => {
    const validPdf = new File(["%PDF-1.4 content"], "resume.pdf", { type: "application/pdf" });
    assert.deepEqual(
        validateUploadSelection({ file: validPdf, company: "Google", role: "Java Developer" }),
        { ok: true }
    );

    // Missing file
    assert.equal(validateUploadSelection({ file: null, company: "Google", role: "Dev" }).ok, false);

    // Route-restored filename stub ({ name }) without File/Blob binary payload
    assert.equal(
        validateUploadSelection({ file: { name: "old.pdf" }, company: "Google", role: "Dev" }).ok,
        false
    );

    // Non-PDF extension
    const txt = new File(["hello"], "notes.txt", { type: "text/plain" });
    assert.equal(validateUploadSelection({ file: txt, company: "Google", role: "Dev" }).ok, false);

    // Empty 0-byte PDF
    const empty = new File([], "empty.pdf", { type: "application/pdf" });
    assert.equal(validateUploadSelection({ file: empty, company: "Google", role: "Dev" }).ok, false);

    // Oversized > 5 MB PDF
    const oversized = {
        name: "big.pdf",
        size: MAX_UPLOAD_BYTES + 1,
        arrayBuffer: async () => new ArrayBuffer(0),
    };
    assert.equal(validateUploadSelection({ file: oversized, company: "Google", role: "Dev" }).ok, false);

    // Missing company / role
    assert.equal(validateUploadSelection({ file: validPdf, company: "", role: "Dev" }).ok, false);
    assert.equal(validateUploadSelection({ file: validPdf, company: "Google", role: "   " }).ok, false);
});

test("7. Upload hook prevents duplicate submissions, clears stale results on failure, and DashboardBody has one evidence checkbox", () => {
    const hookSrc = fs.readFileSync(path.join(srcRoot, "hooks", "useResumeAnalysis.js"), "utf8");
    const bodySrc = fs.readFileSync(path.join(srcRoot, "components", "DashboardBody.jsx"), "utf8");

    assert.match(hookSrc, /inFlightRef\.current\s*\|\|\s*loading/);
    assert.match(hookSrc, /validateUploadSelection\(/);
    assert.match(hookSrc, /clearStaleResult\(\)/);
    assert.match(hookSrc, /setResult\(null\)/);
    assert.match(hookSrc, /finally\s*\{[\s\S]*inFlightRef\.current\s*=\s*false/);

    const checkboxMatches = bodySrc.match(/id=\{evidenceCheckboxId\}/g) || [];
    assert.equal(checkboxMatches.length, 1, "DashboardBody must render exactly one skill-evidence checkbox");
});
