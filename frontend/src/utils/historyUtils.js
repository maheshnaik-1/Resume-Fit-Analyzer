/**
 * Pure utilities for History table operations, CSV safety, date parsing, and comparison selection.
 */

const FORMULA_PREFIX_REGEX = /^[=+\-@\t\r]/;

/**
 * Escapes a CSV cell per RFC 4180 AND guards text cells against spreadsheet formula injection.
 * Numeric values (e.g. ATS scores) are preserved as plain numbers.
 */
export function escapeCsvCell(value) {
    if (value === null || value === undefined) {
        return "";
    }
    if (typeof value === "number" && Number.isFinite(value)) {
        return String(value);
    }
    let text = String(value);
    if (FORMULA_PREFIX_REGEX.test(text)) {
        text = `'${text}`;
    }
    if (/[",\n\r]/.test(text)) {
        return `"${text.replace(/"/g, '""')}"`;
    }
    return text;
}

/**
 * Parses backend timestamp strings ("yyyy-MM-dd HH:mm:ss" or ISO-8601) reliably across browsers.
 */
export function parseHistoryDate(raw) {
    if (!raw || typeof raw !== "string") {
        return null;
    }
    const normalized = raw.trim().replace(" ", "T");
    const date = new Date(normalized);
    return Number.isNaN(date.getTime()) ? null : date;
}

export function formatHistoryDate(raw) {
    const parsed = parseHistoryDate(raw);
    return parsed ? parsed.toLocaleString() : (raw || "Unknown date");
}

export function countDistinctNormalized(items, field) {
    if (!Array.isArray(items)) {
        return 0;
    }
    const set = new Set();
    for (const item of items) {
        const raw = item?.[field];
        if (typeof raw === "string") {
            const clean = raw.trim().replace(/\s+/g, " ").toLowerCase();
            if (clean) {
                set.add(clean);
            }
        }
    }
    return set.size;
}

export function toggleComparisonSelection(selectedIds, candidateId, maxSelected = 2) {
    if (candidateId === null || candidateId === undefined) {
        return selectedIds;
    }
    if (selectedIds.includes(candidateId)) {
        return selectedIds.filter((id) => id !== candidateId);
    }
    if (selectedIds.length >= maxSelected) {
        return selectedIds;
    }
    return [...selectedIds, candidateId];
}

export function clampPage(page, totalPages) {
    if (totalPages <= 0) {
        return 1;
    }
    if (page < 1) {
        return 1;
    }
    if (page > totalPages) {
        return totalPages;
    }
    return page;
}
