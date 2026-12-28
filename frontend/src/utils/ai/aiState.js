/**
 * Centralized Phase 3.2 Browser AI state definitions, preferences, and user-facing labels.
 * Strictly separates "AI enabled in settings" from "model downloaded / ready".
 */

export const AI_STATUS = Object.freeze({
    NOT_ENABLED: "NOT_ENABLED",
    CHECKING: "CHECKING",
    AVAILABLE_WEBGPU: "AVAILABLE_WEBGPU",
    AVAILABLE_WASM: "AVAILABLE_WASM",
    LIMITED: "LIMITED",
    UNSUPPORTED: "UNSUPPORTED",
    MODEL_NOT_DOWNLOADED: "MODEL_NOT_DOWNLOADED",
    MODEL_DOWNLOADING: "MODEL_DOWNLOADING",
    MODEL_READY: "MODEL_READY",
    DOWNLOAD_CANCELLED: "DOWNLOAD_CANCELLED",
    ERROR: "ERROR",
});

export const AI_TIER = Object.freeze({
    LIGHTWEIGHT: "lightweight", // Transformers.js (WebGPU + CPU/WASM fallback)
    ADVANCED: "advanced",       // WebLLM (WebGPU-only, separate opt-in)
});

export const AI_PREFS_STORAGE_KEY = "rfa_ai_preferences";

export function getDefaultAiPreferences() {
    return {
        enabled: false,
        advancedEnabled: false,
    };
}

export function loadAiPreferences(storage = typeof localStorage !== "undefined" ? localStorage : null) {
    if (!storage) {
        return getDefaultAiPreferences();
    }
    try {
        const raw = storage.getItem(AI_PREFS_STORAGE_KEY);
        if (!raw) {
            return getDefaultAiPreferences();
        }
        const parsed = JSON.parse(raw);
        return {
            enabled: Boolean(parsed?.enabled),
            advancedEnabled: Boolean(parsed?.enabled && parsed?.advancedEnabled),
        };
    } catch {
        return getDefaultAiPreferences();
    }
}

export function saveAiPreferences(
    prefs,
    storage = typeof localStorage !== "undefined" ? localStorage : null
) {
    const sanitized = {
        enabled: Boolean(prefs?.enabled),
        advancedEnabled: Boolean(prefs?.enabled && prefs?.advancedEnabled),
    };
    if (!storage) {
        return sanitized;
    }
    try {
        storage.setItem(AI_PREFS_STORAGE_KEY, JSON.stringify(sanitized));
    } catch {
        // Ignore storage quota/privacy-mode failures safely.
    }
    return sanitized;
}

export function isModelReadyStatus(status) {
    return status === AI_STATUS.MODEL_READY;
}

export function isWebGpuAvailableStatus(status) {
    return status === AI_STATUS.AVAILABLE_WEBGPU;
}

export function getAiStatusPresentation(status) {
    switch (status) {
        case AI_STATUS.NOT_ENABLED:
            return {
                label: "Disabled",
                tone: "neutral",
                description: "Browser AI is off. All standard ATS analysis features remain fully available.",
            };
        case AI_STATUS.CHECKING:
            return {
                label: "Checking...",
                tone: "info",
                description: "Running a lightweight browser capability estimate without downloading any models.",
            };
        case AI_STATUS.AVAILABLE_WEBGPU:
            return {
                label: "WebGPU Estimated Ready",
                tone: "success",
                description: "Your browser exposed a WebGPU adapter. Actual model compatibility still depends on device memory and drivers.",
            };
        case AI_STATUS.AVAILABLE_WASM:
            return {
                label: "CPU / WASM Fallback",
                tone: "info",
                description: "WebGPU was not available. Lightweight browser models may run more slowly via WebAssembly; advanced WebGPU-only models are unavailable.",
            };
        case AI_STATUS.LIMITED:
            return {
                label: "Limited Environment",
                tone: "warning",
                description: "Low available storage or memory was detected. Browser AI may be slow or unable to cache larger models.",
            };
        case AI_STATUS.UNSUPPORTED:
            return {
                label: "Unsupported",
                tone: "warning",
                description: "This browser lacks required WebAssembly or Web Worker support. Standard ATS analysis works normally.",
            };
        case AI_STATUS.MODEL_NOT_DOWNLOADED:
            return {
                label: "No Model Downloaded",
                tone: "neutral",
                description: "No AI model is cached in this browser yet. Models are only downloaded after your explicit confirmation.",
            };
        case AI_STATUS.MODEL_DOWNLOADING:
            return {
                label: "Downloading Model",
                tone: "info",
                description: "Downloading model files into browser cache.",
            };
        case AI_STATUS.MODEL_READY:
            return {
                label: "Model Ready",
                tone: "success",
                description: "Cached browser model is ready for local inference.",
            };
        case AI_STATUS.DOWNLOAD_CANCELLED:
            return {
                label: "Download Cancelled",
                tone: "warning",
                description: "Model download was cancelled. You can continue using standard ATS analysis or retry later.",
            };
        case AI_STATUS.ERROR:
        default:
            return {
                label: "Unavailable",
                tone: "error",
                description: "Browser AI encountered an issue. Standard ATS analysis continues working normally.",
            };
    }
}

export function toUserFriendlyAiError(error, fallbackMessage = "Browser AI is temporarily unavailable. Standard ATS analysis continues to work normally.") {
    if (!error) {
        return fallbackMessage;
    }
    const raw = typeof error === "string" ? error : error.message || "";
    const lower = raw.toLowerCase();

    if (lower.includes("cancel") || lower.includes("abort")) {
        return "The AI operation was cancelled.";
    }
    if (lower.includes("quota") || lower.includes("storage")) {
        return "Not enough browser storage is available for AI model caching.";
    }
    if (lower.includes("webgpu") || lower.includes("adapter")) {
        return "WebGPU acceleration is unavailable in this browser or device configuration.";
    }
    if (lower.includes("worker")) {
        return "Unable to start the background AI worker in this browser.";
    }
    return fallbackMessage;
}
