import test from "node:test";
import assert from "node:assert/strict";
import {
    clampPage,
    countDistinctNormalized,
    escapeCsvCell,
    parseHistoryDate,
    toggleComparisonSelection,
} from "./historyUtils.js";

test("escapeCsvCell applies RFC 4180 quoting and spreadsheet formula-injection protection", () => {
    assert.equal(escapeCsvCell("Google"), "Google");
    assert.equal(escapeCsvCell(83.33), "83.33");
    assert.equal(escapeCsvCell(null), "");
    assert.equal(escapeCsvCell('Acme, "Inc."'), '"Acme, ""Inc."""');
    assert.equal(escapeCsvCell("Line1\nLine2"), '"Line1\nLine2"');
    assert.equal(escapeCsvCell("=CMD|' /C calc'!A0"), "'=CMD|' /C calc'!A0");
    assert.equal(escapeCsvCell("+1+1"), "'+1+1");
    assert.equal(escapeCsvCell("-2+3"), "'-2+3");
    assert.equal(escapeCsvCell("@SUM(A1:A2)"), "'@SUM(A1:A2)");
    assert.equal(escapeCsvCell("=1,2"), `"'=1,2"`);
});

test("parseHistoryDate handles SQLite space-separated timestamps and invalid strings", () => {
    const parsed = parseHistoryDate("2026-12-01 10:30:00");
    assert.ok(parsed instanceof Date);
    assert.equal(parsed.getFullYear(), 2026);
    assert.equal(parseHistoryDate("not-a-date"), null);
    assert.equal(parseHistoryDate(""), null);
});

test("countDistinctNormalized groups values case-insensitively with collapsed whitespace", () => {
    const items = [
        { company: "Google", role: "Java Developer" },
        { company: "  google ", role: "java  developer" },
        { company: "Amazon", role: "Frontend Developer" },
        { company: "", role: null },
    ];
    assert.equal(countDistinctNormalized(items, "company"), 2);
    assert.equal(countDistinctNormalized(items, "role"), 2);
});

test("toggleComparisonSelection enforces max 2 distinct selections", () => {
    let sel = [];
    sel = toggleComparisonSelection(sel, 10);
    assert.deepEqual(sel, [10]);
    sel = toggleComparisonSelection(sel, 20);
    assert.deepEqual(sel, [10, 20]);
    // Selecting a third is ignored until one is deselected
    sel = toggleComparisonSelection(sel, 30);
    assert.deepEqual(sel, [10, 20]);
    // Deselecting works
    sel = toggleComparisonSelection(sel, 10);
    assert.deepEqual(sel, [20]);
    sel = toggleComparisonSelection(sel, 30);
    assert.deepEqual(sel, [20, 30]);
});

test("clampPage keeps page within valid bounds", () => {
    assert.equal(clampPage(5, 2), 2);
    assert.equal(clampPage(0, 3), 1);
    assert.equal(clampPage(2, 0), 1);
    assert.equal(clampPage(2, 4), 2);
});
