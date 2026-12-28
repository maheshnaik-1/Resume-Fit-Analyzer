import test from "node:test";
import assert from "node:assert/strict";
import {
    isNotificationUnread,
    getNotificationKey,
    mergeNotificationPages,
    formatNotificationTimestamp,
    resolveNotificationHistoryTarget,
    parseAnalysisIdParam,
    buildPreviewMeta,
    resolveCatalogSetup,
} from "./notificationUtils.js";

test("isNotificationUnread treats 0 and null/undefined as unread and 1 as read", () => {
    assert.equal(isNotificationUnread({ is_read: 0 }), true);
    assert.equal(isNotificationUnread({ is_read: null }), true);
    assert.equal(isNotificationUnread({}), true);
    assert.equal(isNotificationUnread({ is_read: 1 }), false);
    assert.equal(isNotificationUnread(null), false);
});

test("getNotificationKey prefers stable notification id", () => {
    assert.equal(getNotificationKey({ id: 42, message: "Hi" }, 3), "notif-42");
    const legacy = getNotificationKey({ message: "Legacy", type: "analysis", created_at: "2026-01-01 10:00:00" }, 2);
    assert.ok(legacy.startsWith("notif-legacy-"));
});

test("mergeNotificationPages deduplicates by id and preserves order", () => {
    const page1 = [
        { id: 10, message: "Newest" },
        { id: 9, message: "Second" },
    ];
    const page2 = [
        { id: 9, message: "Duplicate second" },
        { id: 8, message: "Third" },
    ];
    const merged = mergeNotificationPages(page1, page2);
    assert.deepEqual(
        merged.map((n) => n.id),
        [10, 9, 8]
    );
    assert.equal(merged[1].message, "Second");
});

test("resolveNotificationHistoryTarget uses direct history_id and never falls back to timestamps", () => {
    const notif = {
        id: 5,
        type: "analysis",
        history_id: 999,
        created_at: "2026-10-01 10:00:00",
        message: "Resume analyzed for Google - Backend Developer",
    };
    const history = [
        { id: 12, company: "Google", role: "Backend Developer", analyzed_at: "2026-10-01 10:00:00" },
    ];
    assert.deepEqual(resolveNotificationHistoryTarget(notif, history), {
        mode: "direct",
        historyId: 999,
    });
});

test("resolveNotificationHistoryTarget preserves legacy heuristics when history_id is null", () => {
    const legacyExact = {
        id: 1,
        type: "analysis",
        history_id: null,
        created_at: "2026-10-01 10:00:00",
        message: "Resume analyzed for Google - Backend Developer",
    };
    const legacyFuzzy = {
        id: 2,
        type: "analysis",
        history_id: null,
        created_at: "2026-10-02 12:00:01",
        message: "Resume analyzed for Amazon - Cloud Engineer",
    };
    const history = [
        { id: 10, company: "Google", role: "Backend Developer", analyzed_at: "2026-10-01 10:00:00" },
        { id: 20, company: "Amazon", role: "Cloud Engineer", analyzed_at: "2026-10-02 12:00:00" },
    ];

    assert.deepEqual(resolveNotificationHistoryTarget(legacyExact, history), {
        mode: "legacy",
        historyId: 10,
    });
    assert.deepEqual(resolveNotificationHistoryTarget(legacyFuzzy, history), {
        mode: "legacy",
        historyId: 20,
    });
    assert.deepEqual(resolveNotificationHistoryTarget({ type: "info", message: "Hi" }, history), {
        mode: "none",
        historyId: null,
    });
});

test("formatNotificationTimestamp handles valid, invalid, and missing values", () => {
    assert.equal(formatNotificationTimestamp(""), "Unknown time");
    assert.equal(formatNotificationTimestamp("not-a-date"), "not-a-date");
    const formatted = formatNotificationTimestamp("2026-10-01 10:30:00");
    assert.ok(typeof formatted === "string" && formatted.length > 0 && formatted !== "Unknown time");
});

test("parseAnalysisIdParam accepts only positive safe integers", () => {
    assert.equal(parseAnalysisIdParam("42"), 42);
    assert.equal(parseAnalysisIdParam(" 105 "), 105);
    assert.equal(parseAnalysisIdParam("0"), null);
    assert.equal(parseAnalysisIdParam("-5"), null);
    assert.equal(parseAnalysisIdParam("12.5"), null);
    assert.equal(parseAnalysisIdParam("abc"), null);
    assert.equal(parseAnalysisIdParam(""), null);
    assert.equal(parseAnalysisIdParam(null), null);
});

test("buildPreviewMeta extracts consistent preview metadata", () => {
    const meta = buildPreviewMeta(
        77,
        { company: "Google", role: "Java Developer" },
        { id: 77, company: "Old", role: "Old Role", analyzed_at: "2026-10-01 10:00:00" }
    );
    assert.deepEqual(meta, {
        historyId: 77,
        company: "Google",
        role: "Java Developer",
        analyzedAt: "2026-10-01 10:00:00",
    });
});

test("resolveCatalogSetup restores valid selections and clears stale company on catalog miss", () => {
    const companyRoles = {
        Google: ["Java Developer", "Data Analyst"],
    };
    const jobDescriptions = {
        Google: {
            "Java Developer": ["Java", "Spring Boot", "SQL"],
        },
    };

    const valid = resolveCatalogSetup("google", "java developer", ["Fallback"], companyRoles, jobDescriptions);
    assert.deepEqual(valid, {
        company: "Google",
        role: "Java Developer",
        requiredSkills: ["Java", "Spring Boot", "SQL"],
        jobDescription: "Java Spring Boot SQL",
        warning: "",
    });
    assert.equal("file" in valid, false);

    const missingCompany = resolveCatalogSetup("UnknownCorp", "Engineer", ["Java"], companyRoles, jobDescriptions);
    assert.equal(missingCompany.company, "");
    assert.equal(missingCompany.role, "");
    assert.deepEqual(missingCompany.requiredSkills, []);
    assert.equal(missingCompany.jobDescription, "");
    assert.ok(missingCompany.warning.includes("UnknownCorp"));

    const invalidRole = resolveCatalogSetup("Google", "Astronaut", [], companyRoles, jobDescriptions);
    assert.equal(invalidRole.company, "Google");
    assert.equal(invalidRole.role, "");
    assert.deepEqual(invalidRole.requiredSkills, []);
    assert.ok(invalidRole.warning.includes("Astronaut"));
});
