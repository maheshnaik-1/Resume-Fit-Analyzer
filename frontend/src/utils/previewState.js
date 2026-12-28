import { parseAnalysisIdParam } from "./notificationUtils.js";

const ANALYSIS_PREFIX = "Resume analyzed for ";

/**
 * Parses company & role from a standard analysis notification message
 * ("Resume analyzed for <Company> - <Role>").
 */
export function parseAnalysisMessageMeta(message) {
    if (typeof message !== "string" || !message.startsWith(ANALYSIS_PREFIX)) {
        return { company: "", role: "" };
    }
    const remainder = message.slice(ANALYSIS_PREFIX.length);
    const parts = remainder.split(" - ");
    if (parts.length < 2) {
        return { company: "", role: "" };
    }
    return {
        company: parts[0].trim(),
        role: parts.slice(1).join(" - ").trim(),
    };
}

/**
 * Builds authoritative preview metadata for the currently selected saved analysis.
 * Never borrows values from a previously opened preview.
 */
export function resolveAuthoritativePreviewMeta({
    historyId = null,
    resultData = null,
    matchedHistory = null,
    notificationItem = null,
} = {}) {
    const msgMeta = parseAnalysisMessageMeta(notificationItem?.message);

    const company =
        (typeof resultData?.company === "string" && resultData.company.trim()) ||
        (typeof resultData?.target_company === "string" && resultData.target_company.trim()) ||
        (typeof matchedHistory?.company === "string" && matchedHistory.company.trim()) ||
        msgMeta.company ||
        "";

    const role =
        (typeof resultData?.role === "string" && resultData.role.trim()) ||
        (typeof resultData?.target_role === "string" && resultData.target_role.trim()) ||
        (typeof matchedHistory?.role === "string" && matchedHistory.role.trim()) ||
        msgMeta.role ||
        "";

    const analyzedAt =
        (typeof matchedHistory?.analyzed_at === "string" && matchedHistory.analyzed_at.trim()) ||
        (typeof resultData?.analyzed_at === "string" && resultData.analyzed_at.trim()) ||
        (typeof notificationItem?.created_at === "string" && notificationItem.created_at.trim()) ||
        "";

    return {
        historyId: historyId ?? matchedHistory?.id ?? notificationItem?.history_id ?? null,
        company,
        role,
        analyzedAt,
    };
}

/**
 * Determines what the URL restoration effect should do for a given URL `analysisId`
 * and the ref tracking the last handled/active URL ID.
 *
 * Keeping `lastHandledUrlId` equal to the just-closed ID until the URL actually clears
 * guarantees Close Preview can never trigger a spurious reload on an intermediate render.
 */
export function evaluateUrlAnalysisLoad(analysisIdQuery, lastHandledUrlId) {
    if (!analysisIdQuery) {
        return { action: "clear", parsedId: null };
    }
    const parsedId = parseAnalysisIdParam(analysisIdQuery);
    if (!parsedId) {
        return { action: "invalid", parsedId: null };
    }
    if (lastHandledUrlId === parsedId) {
        return { action: "skip", parsedId };
    }
    return { action: "fetch", parsedId };
}

/**
 * Pure monotonic request guard with optional AbortController support.
 * Ensures stale asynchronous responses can never overwrite a newer selection or a closed preview.
 */
export function createPreviewRequestGuard() {
    let seq = 0;
    let activeController = null;

    return {
        begin() {
            if (activeController && typeof activeController.abort === "function") {
                activeController.abort();
            }
            seq += 1;
            activeController =
                typeof AbortController !== "undefined" ? new AbortController() : null;
            return {
                seq,
                signal: activeController ? activeController.signal : undefined,
            };
        },
        cancel() {
            if (activeController && typeof activeController.abort === "function") {
                activeController.abort();
            }
            activeController = null;
            seq += 1;
            return seq;
        },
        isCurrent(requestSeq, signal) {
            return requestSeq === seq && !(signal && signal.aborted);
        },
        getCurrentSeq() {
            return seq;
        },
    };
}

/**
 * Builds the route state carried from Dashboard to History/Profile and back so
 * saved-analysis preview mode, metadata, and URL ID are never dropped.
 */
export function buildDashboardRouteState({
    result = null,
    isHistoryPreview = false,
    previewMeta = null,
    analysisId = null,
    company = "",
    role = "",
    requiredSkills = [],
    fileName = "",
} = {}) {
    const resolvedId =
        analysisId ?? previewMeta?.historyId ?? null;
    return {
        dashboardState: {
            result,
            isHistoryPreview: Boolean(isHistoryPreview && result),
            previewMeta: isHistoryPreview && result ? previewMeta : null,
            analysisId: isHistoryPreview && result ? resolvedId : null,
            company,
            role,
            requiredSkills,
            fileName: fileName || "",
        },
    };
}

/**
 * Builds the Dashboard URL to navigate back to from History/Profile.
 */
export function buildDashboardReturnUrl(locationState) {
    const candidateId =
        locationState?.dashboardState?.isHistoryPreview && locationState?.dashboardState?.analysisId
            ? locationState.dashboardState.analysisId
            : locationState?.previewMeta?.historyId ?? null;
    const parsedId = candidateId != null ? parseAnalysisIdParam(String(candidateId)) : null;
    return parsedId ? `/dashboard?analysisId=${encodeURIComponent(String(parsedId))}` : "/dashboard";
}

/**
 * Extracts authoritative initial Dashboard state from React Router `location.state`
 * and URL `analysisIdQuery`.
 */
export function extractInitialDashboardPreview(locationState, analysisIdQuery) {
    const urlId = parseAnalysisIdParam(analysisIdQuery || "");

    if (locationState?.analysisResult) {
        const meta = locationState.previewMeta || resolveAuthoritativePreviewMeta({
            historyId: urlId,
            resultData: locationState.analysisResult,
        });
        return {
            result: locationState.analysisResult,
            isHistoryPreview: true,
            previewMeta: meta,
            lastHandledUrlId: meta.historyId ?? urlId ?? null,
        };
    }

    const ds = locationState?.dashboardState;
    if (ds?.result) {
        const isPreview = Boolean(ds.isHistoryPreview || ds.analysisId || urlId);
        const meta = isPreview
            ? resolveAuthoritativePreviewMeta({
                historyId: ds.analysisId ?? ds.previewMeta?.historyId ?? urlId ?? null,
                resultData: ds.result,
                matchedHistory: ds.previewMeta
                    ? {
                        id: ds.previewMeta.historyId,
                        company: ds.previewMeta.company,
                        role: ds.previewMeta.role,
                        analyzed_at: ds.previewMeta.analyzedAt,
                    }
                    : null,
            })
            : null;
        return {
            result: ds.result,
            isHistoryPreview: isPreview,
            previewMeta: meta,
            lastHandledUrlId: meta?.historyId ?? urlId ?? null,
        };
    }

    return {
        result: null,
        isHistoryPreview: false,
        previewMeta: null,
        lastHandledUrlId: null,
    };
}
