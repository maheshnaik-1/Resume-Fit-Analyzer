import { AI_STATUS, AI_TIER, toUserFriendlyAiError } from "./aiState.js";

/**
 * Isolated Cache Storage namespace prefix for future browser AI model weights.
 * Never store resume text, JWTs, or refresh tokens in this cache.
 */
export const AI_MODEL_CACHE_PREFIX = "rfa-ai-models-";

/**
 * Validates model metadata for future phases.
 * Phase 3.2 intentionally ships NO active downloadable model definitions.
 */
export function createModelDescriptor({
    id,
    name,
    tier = AI_TIER.LIGHTWEIGHT,
    source = "",
    revision = "",
    approximateBytes = null,
    requiresWebGpu = false,
} = {}) {
    return {
        id: typeof id === "string" ? id.trim() : "",
        name: typeof name === "string" ? name.trim() : "",
        tier: tier === AI_TIER.ADVANCED ? AI_TIER.ADVANCED : AI_TIER.LIGHTWEIGHT,
        source: typeof source === "string" ? source.trim() : "",
        revision: typeof revision === "string" ? revision.trim() : "",
        approximateBytes:
            typeof approximateBytes === "number" && Number.isFinite(approximateBytes) && approximateBytes > 0
                ? approximateBytes
                : null,
        requiresWebGpu: Boolean(requiresWebGpu),
    };
}

/**
 * Checks whether estimated free browser storage can reasonably hold a model download.
 * Returns `{ eligible, reason }` without assuming `storage.availableBytes` is present.
 */
export function checkModelStorageEligibility(requiredBytes, storageInfo) {
    if (typeof requiredBytes !== "number" || !Number.isFinite(requiredBytes) || requiredBytes <= 0) {
        return {
            eligible: true,
            reason: "Model size is not yet specified.",
        };
    }
    const available = storageInfo?.availableBytes;
    if (typeof available !== "number" || !Number.isFinite(available)) {
        return {
            eligible: true,
            reason: "Storage estimate unavailable; download size must still be confirmed by the user.",
        };
    }
    if (available < requiredBytes) {
        return {
            eligible: false,
            reason: "Insufficient estimated browser storage for this model.",
        };
    }
    return {
        eligible: true,
        reason: "",
    };
}

/**
 * Lists only cache names owned by this AI model layer.
 */
export async function listAiModelCaches(cacheApi = typeof caches !== "undefined" ? caches : null) {
    if (!cacheApi || typeof cacheApi.keys !== "function") {
        return [];
    }
    try {
        const keys = await cacheApi.keys();
        return keys.filter((key) => typeof key === "string" && key.startsWith(AI_MODEL_CACHE_PREFIX));
    } catch {
        return [];
    }
}

/**
 * Clears ONLY AI model caches (`rfa-ai-models-*`). Leaves all other app storage untouched.
 */
export async function clearAiModelCaches(cacheApi = typeof caches !== "undefined" ? caches : null) {
    if (!cacheApi || typeof cacheApi.keys !== "function" || typeof cacheApi.delete !== "function") {
        return { clearedCount: 0, supported: false };
    }
    const names = await listAiModelCaches(cacheApi);
    let clearedCount = 0;
    for (const name of names) {
        try {
            const deleted = await cacheApi.delete(name);
            if (deleted) clearedCount += 1;
        } catch {
            // Continue clearing remaining AI caches safely.
        }
    }
    return { clearedCount, supported: true };
}

/**
 * Model lifecycle manager abstraction for Phase 3.3+ integration.
 * Phase 3.2 performs ZERO model downloads and NEVER fabricates progress.
 */
export function createModelLifecycleManager({
    cacheApi = typeof caches !== "undefined" ? caches : null,
} = {}) {
    let state = {
        status: AI_STATUS.MODEL_NOT_DOWNLOADED,
        model: null,
        progress: null,
        error: "",
    };

    const getState = () => ({ ...state });

    const inspectCachedModel = async (modelMeta) => {
        if (!modelMeta?.id) {
            state = {
                status: AI_STATUS.MODEL_NOT_DOWNLOADED,
                model: null,
                progress: null,
                error: "",
            };
            return getState();
        }
        try {
            const names = await listAiModelCaches(cacheApi);
            const expectedName = `${AI_MODEL_CACHE_PREFIX}${modelMeta.id}`;
            if (!names.includes(expectedName)) {
                state = {
                    status: AI_STATUS.MODEL_NOT_DOWNLOADED,
                    model: modelMeta,
                    progress: null,
                    error: "",
                };
                return getState();
            }
            const cache = await cacheApi.open(expectedName);
            const entries = await cache.keys();
            if (!entries || entries.length === 0) {
                state = {
                    status: AI_STATUS.MODEL_NOT_DOWNLOADED,
                    model: modelMeta,
                    progress: null,
                    error: "",
                };
                return getState();
            }
            state = {
                status: AI_STATUS.MODEL_READY,
                model: modelMeta,
                progress: 1,
                error: "",
            };
            return getState();
        } catch {
            // Browser storage eviction or invalid cache falls back gracefully to not downloaded.
            state = {
                status: AI_STATUS.MODEL_NOT_DOWNLOADED,
                model: modelMeta,
                progress: null,
                error: "",
            };
            return getState();
        }
    };

    const cancelDownload = () => {
        state = {
            ...state,
            status: AI_STATUS.DOWNLOAD_CANCELLED,
            progress: null,
            error: "",
        };
        return getState();
    };

    const resetError = () => {
        state = {
            ...state,
            status: AI_STATUS.MODEL_NOT_DOWNLOADED,
            progress: null,
            error: "",
        };
        return getState();
    };

    const startDownload = async () => {
        state = {
            ...state,
            status: AI_STATUS.ERROR,
            progress: null,
            error: "Model downloads are not enabled in Phase 3.2. No files were downloaded.",
        };
        return getState();
    };

    const clearCache = async () => {
        try {
            const result = await clearAiModelCaches(cacheApi);
            state = {
                status: AI_STATUS.MODEL_NOT_DOWNLOADED,
                model: null,
                progress: null,
                error: "",
            };
            return { ...result, state: getState() };
        } catch (err) {
            state = {
                ...state,
                status: AI_STATUS.ERROR,
                error: toUserFriendlyAiError(err, "Unable to clear browser AI cache."),
            };
            return { clearedCount: 0, supported: false, state: getState() };
        }
    };

    return {
        getState,
        inspectCachedModel,
        startDownload,
        cancelDownload,
        resetError,
        clearCache,
    };
}
