/**
 * Pure utilities for Phase 2.5 Notification Management & Polish.
 */

const NOTIFICATION_CHANNEL_NAME = "rfa_notifications";
const ANALYSIS_MESSAGE_PREFIX = "Resume analyzed for ";

export function isNotificationUnread(item) {
    if (!item || typeof item !== "object") {
        return false;
    }
    return item.is_read === 0 || item.is_read === null || item.is_read === undefined;
}

export function getNotificationKey(item, index = 0) {
    if (item && item.id !== null && item.id !== undefined) {
        return `notif-${item.id}`;
    }
    return `notif-legacy-${item?.created_at || ""}-${item?.type || ""}-${item?.message || ""}-${index}`;
}

export function mergeNotificationPages(existingItems, incomingItems) {
    const existing = Array.isArray(existingItems) ? existingItems : [];
    const incoming = Array.isArray(incomingItems) ? incomingItems : [];
    const seen = new Set();
    const merged = [];

    for (const item of [...existing, ...incoming]) {
        if (!item || typeof item !== "object") continue;
        const key =
            item.id !== null && item.id !== undefined
                ? `id:${item.id}`
                : `legacy:${item.created_at || ""}|${item.type || ""}|${item.message || ""}`;
        if (seen.has(key)) continue;
        seen.add(key);
        merged.push(item);
    }
    return merged;
}

export function formatNotificationTimestamp(raw) {
    if (!raw || typeof raw !== "string") {
        return "Unknown time";
    }
    const normalized = raw.trim().replace(" ", "T");
    const date = new Date(normalized);
    if (Number.isNaN(date.getTime())) {
        return raw;
    }
    return date.toLocaleString();
}

/**
 * Resolves the target history record for an "analysis" notification.
 *
 * Rules:
 * 1. If `item.history_id` is non-null, ALWAYS use direct lookup (`mode: "direct"`)
 *    and NEVER fall back to timestamp heuristics (even if the linked record was deleted).
 * 2. If `item.history_id` is null/undefined (legacy notification), preserve the exact
 *    3-step timestamp/company/role fallback heuristics (`mode: "legacy"`).
 */
export function resolveNotificationHistoryTarget(item, historyList) {
    if (!item || item.type !== "analysis") {
        return { mode: "none", historyId: null };
    }

    if (item.history_id !== null && item.history_id !== undefined) {
        return { mode: "direct", historyId: item.history_id };
    }

    const currentHistory = Array.isArray(historyList) ? historyList : [];
    let parsedCompany = "";
    let parsedRole = "";
    if (item.message && item.message.startsWith(ANALYSIS_MESSAGE_PREFIX)) {
        const remainder = item.message.slice(ANALYSIS_MESSAGE_PREFIX.length);
        const parts = remainder.split(" - ");
        if (parts.length >= 2) {
            parsedCompany = parts[0].trim().toLowerCase();
            parsedRole = parts.slice(1).join(" - ").trim().toLowerCase();
        }
    }

    // 1. Exact match on analyzed_at === created_at AND matching company/role
    let matched = currentHistory.find((h) => {
        if (h.analyzed_at !== item.created_at) return false;
        if (parsedCompany && parsedRole) {
            return (
                h.company?.trim().toLowerCase() === parsedCompany &&
                h.role?.trim().toLowerCase() === parsedRole
            );
        }
        return true;
    });

    // 2. Exact match on analyzed_at === created_at alone
    if (!matched) {
        matched = currentHistory.find((h) => h.analyzed_at === item.created_at);
    }

    // 3. Close timestamp match (within 2 seconds) with matching company & role
    if (!matched && parsedCompany && parsedRole && item.created_at) {
        const notifTime = new Date(item.created_at.replace(" ", "T")).getTime();
        if (!Number.isNaN(notifTime)) {
            matched = currentHistory.find((h) => {
                if (
                    h.company?.trim().toLowerCase() !== parsedCompany ||
                    h.role?.trim().toLowerCase() !== parsedRole
                ) {
                    return false;
                }
                const histTime = new Date((h.analyzed_at || "").replace(" ", "T")).getTime();
                if (Number.isNaN(histTime)) return false;
                return Math.abs(notifTime - histTime) <= 2000;
            });
        }
    }

    return {
        mode: "legacy",
        historyId: matched?.id ?? null,
    };
}

export function parseAnalysisIdParam(rawValue) {
    if (typeof rawValue !== "string") {
        return null;
    }
    const trimmed = rawValue.trim();
    if (!/^\d+$/.test(trimmed)) {
        return null;
    }
    const parsed = Number.parseInt(trimmed, 10);
    if (!Number.isSafeInteger(parsed) || parsed <= 0) {
        return null;
    }
    return parsed;
}

export function buildPreviewMeta(historyId, resultData, matchedHistory = null) {
    const company =
        resultData?.company ||
        resultData?.target_company ||
        matchedHistory?.company ||
        "";
    const role =
        resultData?.role ||
        resultData?.target_role ||
        matchedHistory?.role ||
        "";
    const analyzedAt =
        matchedHistory?.analyzed_at ||
        resultData?.analyzed_at ||
        "";
    return {
        historyId: historyId ?? matchedHistory?.id ?? null,
        company,
        role,
        analyzedAt,
    };
}

/**
 * Resolves Analysis Setup form values from a saved analysis without touching any PDF file.
 * Always clears `company` when the target company is absent from the catalog (fixes stale company bug).
 */
export function resolveCatalogSetup(
    targetCompany,
    targetRole,
    jobSkills,
    companyRoles = {},
    jobDescriptions = {}
) {
    const cleanCompany = typeof targetCompany === "string" ? targetCompany.trim() : "";
    const cleanRole = typeof targetRole === "string" ? targetRole.trim() : "";

    const catalogCompanyKey = Object.keys(companyRoles).find(
        (c) => c.toLowerCase() === cleanCompany.toLowerCase()
    );

    if (!catalogCompanyKey) {
        return {
            company: "",
            role: "",
            requiredSkills: [],
            jobDescription: "",
            warning: cleanCompany
                ? `Company "${cleanCompany}" could not be found in the catalog.`
                : "",
        };
    }

    const validRole = (companyRoles[catalogCompanyKey] || []).find(
        (r) => r.toLowerCase() === cleanRole.toLowerCase()
    );

    if (!validRole) {
        return {
            company: catalogCompanyKey,
            role: "",
            requiredSkills: [],
            jobDescription: "",
            warning: cleanRole
                ? `Role "${cleanRole}" is not valid for ${catalogCompanyKey}.`
                : "",
        };
    }

    const catalogSkills = jobDescriptions?.[catalogCompanyKey]?.[validRole];
    if (Array.isArray(catalogSkills) && catalogSkills.length > 0) {
        return {
            company: catalogCompanyKey,
            role: validRole,
            requiredSkills: catalogSkills,
            jobDescription: catalogSkills.join(" "),
            warning: "",
        };
    }

    if (Array.isArray(jobSkills) && jobSkills.length > 0) {
        return {
            company: catalogCompanyKey,
            role: validRole,
            requiredSkills: jobSkills,
            jobDescription: jobSkills.join(" "),
            warning: "",
        };
    }

    return {
        company: catalogCompanyKey,
        role: validRole,
        requiredSkills: [],
        jobDescription: "",
        warning: "",
    };
}

let notificationChannel = null;

function getNotificationChannel() {
    if (typeof BroadcastChannel === "undefined") {
        return null;
    }
    if (!notificationChannel) {
        notificationChannel = new BroadcastChannel(NOTIFICATION_CHANNEL_NAME);
    }
    return notificationChannel;
}

export function broadcastNotificationsUpdated() {
    try {
        const channel = getNotificationChannel();
        if (channel) {
            // Non-secret event signal only (no PII, no tokens).
            channel.postMessage({ type: "NOTIFICATIONS_UPDATED", ts: Date.now() });
        }
    } catch {
        // Ignore cross-tab broadcast failures.
    }
}

export function subscribeNotificationsUpdated(callback) {
    const channel = getNotificationChannel();
    if (!channel || typeof callback !== "function") {
        return () => {};
    }
    const handler = (event) => {
        if (event?.data?.type === "NOTIFICATIONS_UPDATED") {
            callback(event.data);
        }
    };
    channel.addEventListener("message", handler);
    return () => {
        channel.removeEventListener("message", handler);
    };
}
