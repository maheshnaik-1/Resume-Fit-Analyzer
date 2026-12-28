import test from "node:test";
import assert from "node:assert/strict";
import {
    buildDashboardReturnUrl,
    buildDashboardRouteState,
    createPreviewRequestGuard,
    evaluateUrlAnalysisLoad,
    extractInitialDashboardPreview,
    parseAnalysisMessageMeta,
    resolveAuthoritativePreviewMeta,
} from "./previewState.js";
import { resolveCatalogSetup } from "./notificationUtils.js";

test("1. Opening analysis A then analysis B replaces metadata cleanly without leaking A into B", () => {
    const metaA = resolveAuthoritativePreviewMeta({
        historyId: 101,
        resultData: { company: "Google", role: "Data Analyst" },
        matchedHistory: { id: 101, analyzed_at: "2026-12-01 10:00:00" },
    });
    const metaB = resolveAuthoritativePreviewMeta({
        historyId: 202,
        resultData: {},
        notificationItem: {
            id: 55,
            history_id: 202,
            message: "Resume analyzed for Amazon - Cloud Engineer",
            created_at: "2026-12-02 12:00:00",
        },
    });
    assert.deepEqual(metaA, {
        historyId: 101,
        company: "Google",
        role: "Data Analyst",
        analyzedAt: "2026-12-01 10:00:00",
    });
    assert.deepEqual(metaB, {
        historyId: 202,
        company: "Amazon",
        role: "Cloud Engineer",
        analyzedAt: "2026-12-02 12:00:00",
    });
});

test("2. Closing preview keeps lastHandledUrlId skipped until URL clears so effect never reloads", () => {
    // Intermediate render while searchParams still holds "299" after Close Preview clicked.
    assert.deepEqual(evaluateUrlAnalysisLoad("299", 299), {
        action: "skip",
        parsedId: 299,
    });
    // Next tick when searchParams clears to null -> resets cleanly.
    assert.deepEqual(evaluateUrlAnalysisLoad(null, 299), {
        action: "clear",
        parsedId: null,
    });
    // Later reopening the same ID fetches cleanly again.
    assert.deepEqual(evaluateUrlAnalysisLoad("299", null), {
        action: "fetch",
        parsedId: 299,
    });
});

test("3. Closing preview while a fetch is pending cancels the request and marks it stale", () => {
    const guard = createPreviewRequestGuard();
    const req = guard.begin();
    assert.equal(guard.isCurrent(req.seq, req.signal), true);

    guard.cancel();
    assert.equal(req.signal.aborted, true);
    assert.equal(guard.isCurrent(req.seq, req.signal), false);
});

test("4. Refreshing a valid analysis URL triggers fetch and restores authoritative metadata", () => {
    assert.deepEqual(evaluateUrlAnalysisLoad("299", null), {
        action: "fetch",
        parsedId: 299,
    });
    const initial = extractInitialDashboardPreview(null, "299");
    assert.equal(initial.result, null);
    assert.equal(initial.isHistoryPreview, false);
    assert.equal(initial.lastHandledUrlId, null);
});

test("5. Navigating Dashboard -> History -> Dashboard preserves preview mode, metadata, and analysisId URL", () => {
    const routeState = buildDashboardRouteState({
        result: { ats_score: 75, company: "Microsoft", role: "Backend Developer" },
        isHistoryPreview: true,
        previewMeta: {
            historyId: 299,
            company: "Microsoft",
            role: "Backend Developer",
            analyzedAt: "2026-12-28 11:00:00",
        },
        company: "Google",
        role: "Data Analyst",
        requiredSkills: ["SQL"],
        fileName: "draft.pdf",
    });

    const returnUrl = buildDashboardReturnUrl(routeState);
    assert.equal(returnUrl, "/dashboard?analysisId=299");

    const restored = extractInitialDashboardPreview(routeState, "299");
    assert.equal(restored.isHistoryPreview, true);
    assert.equal(restored.previewMeta.historyId, 299);
    assert.equal(restored.previewMeta.company, "Microsoft");
    assert.equal(restored.previewMeta.role, "Backend Developer");
    assert.equal(restored.lastHandledUrlId, 299);
    assert.deepEqual(evaluateUrlAnalysisLoad("299", restored.lastHandledUrlId), {
        action: "skip",
        parsedId: 299,
    });
});

test("6. Opening a second notification after returning from History fetches B and replaces A cleanly", () => {
    const fromHistory = buildDashboardRouteState({
        result: { company: "Google", role: "Data Analyst" },
        isHistoryPreview: true,
        previewMeta: { historyId: 10, company: "Google", role: "Data Analyst", analyzedAt: "2026-12-01 09:00:00" },
    });
    const restored = extractInitialDashboardPreview(fromHistory, "10");
    assert.equal(restored.lastHandledUrlId, 10);

    // User opens notification B (id=20)
    assert.deepEqual(evaluateUrlAnalysisLoad("20", restored.lastHandledUrlId), {
        action: "fetch",
        parsedId: 20,
    });
    const metaB = resolveAuthoritativePreviewMeta({
        historyId: 20,
        resultData: { company: "Apple", role: "iOS Developer" },
        matchedHistory: { id: 20, company: "Apple", role: "iOS Developer", analyzed_at: "2026-12-05 15:00:00" },
    });
    assert.equal(metaB.company, "Apple");
    assert.equal(metaB.role, "iOS Developer");
    assert.equal(metaB.historyId, 20);
});

test("7. Restore Setup after refresh resolves exact company/role/skills from preview metadata", () => {
    const refreshedMeta = resolveAuthoritativePreviewMeta({
        historyId: 299,
        resultData: { company: "Google", role: "Java Developer", job_skills: ["Java", "SQL"] },
    });
    const setup = resolveCatalogSetup(
        refreshedMeta.company,
        refreshedMeta.role,
        ["Java", "SQL"],
        { Google: ["Java Developer"] },
        { Google: { "Java Developer": ["Java", "Spring Boot", "SQL"] } }
    );
    assert.deepEqual(setup, {
        company: "Google",
        role: "Java Developer",
        requiredSkills: ["Java", "Spring Boot", "SQL"],
        jobDescription: "Java Spring Boot SQL",
        warning: "",
    });
});

test("8. Reset while a saved analysis is open cancels pending fetch and clears preview route state", () => {
    const guard = createPreviewRequestGuard();
    const pending = guard.begin();
    guard.cancel();
    assert.equal(guard.isCurrent(pending.seq, pending.signal), false);

    const clearedState = buildDashboardRouteState({
        result: null,
        isHistoryPreview: false,
        previewMeta: null,
        company: "",
        role: "",
        requiredSkills: [],
        fileName: "",
    });
    assert.equal(buildDashboardReturnUrl(clearedState), "/dashboard");
    assert.equal(clearedState.dashboardState.isHistoryPreview, false);
    assert.equal(clearedState.dashboardState.analysisId, null);
});

test("9. Invalid analysis IDs are rejected safely", () => {
    assert.deepEqual(evaluateUrlAnalysisLoad("abc", null), { action: "invalid", parsedId: null });
    assert.deepEqual(evaluateUrlAnalysisLoad("0", null), { action: "invalid", parsedId: null });
    assert.deepEqual(evaluateUrlAnalysisLoad("-9", null), { action: "invalid", parsedId: null });
    assert.deepEqual(evaluateUrlAnalysisLoad("12.3", null), { action: "invalid", parsedId: null });
});

test("10. An older API response arriving after a newer request is ignored by the request guard", async () => {
    const guard = createPreviewRequestGuard();
    let activeCompany = "";

    const reqA = guard.begin();
    const reqB = guard.begin();

    assert.equal(reqA.signal.aborted, true);
    assert.equal(reqB.signal.aborted, false);

    // Newer response B arrives first.
    if (guard.isCurrent(reqB.seq, reqB.signal)) {
        activeCompany = "Amazon";
    }
    // Older response A arrives later -> MUST be ignored.
    if (guard.isCurrent(reqA.seq, reqA.signal)) {
        activeCompany = "Google";
    }

    assert.equal(activeCompany, "Amazon");
});

test("parseAnalysisMessageMeta extracts company and role safely including hyphenated roles", () => {
    assert.deepEqual(
        parseAnalysisMessageMeta("Resume analyzed for Microsoft - Full-Stack - Engineer"),
        { company: "Microsoft", role: "Full-Stack - Engineer" }
    );
    assert.deepEqual(parseAnalysisMessageMeta("Welcome!"), { company: "", role: "" });
});
