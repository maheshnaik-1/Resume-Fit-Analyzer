import { AI_STATUS } from "./aiState.js";

/**
 * Thresholds are conservative estimates only — never guarantees.
 * They never rely on hardcoded GPU vendor or model strings.
 */
export const MIN_RECOMMENDED_STORAGE_BYTES = 250 * 1024 * 1024; // 250 MB estimate
export const MIN_RECOMMENDED_DEVICE_MEMORY_GB = 4;

/**
 * Formats byte counts into human-readable units safely.
 */
export function formatBytes(bytes) {
    if (typeof bytes !== "number" || !Number.isFinite(bytes) || bytes < 0) {
        return "Unavailable";
    }
    if (bytes === 0) {
        return "0 B";
    }
    const units = ["B", "KB", "MB", "GB", "TB"];
    let value = bytes;
    let idx = 0;
    while (value >= 1024 && idx < units.length - 1) {
        value /= 1024;
        idx += 1;
    }
    return `${value >= 10 || idx === 0 ? value.toFixed(0) : value.toFixed(1)} ${units[idx]}`;
}

/**
 * Performs a lightweight, non-blocking browser AI capability estimate.
 * - Does NOT download any model.
 * - Does NOT initialize a WebGPU device (`requestDevice` is avoided).
 * - Does NOT assume `navigator.deviceMemory` or `navigator.storage` exist.
 * - Does NOT claim any specific GPU vendor/model is guaranteed compatible.
 */
export async function detectBrowserAiCapabilities(env = {}) {
    const nav = env.navigator ?? (typeof navigator !== "undefined" ? navigator : null);
    const win = env.window ?? (typeof globalThis !== "undefined" ? globalThis : null);

    const hasWorker = typeof win?.Worker === "function";
    const hasWebAssembly = typeof win?.WebAssembly === "object" && win.WebAssembly !== null;
    const hasCacheStorage = Boolean(win?.caches && typeof win.caches.open === "function");
    const isCrossOriginIsolated = Boolean(win?.crossOriginIsolated);
    const hasSharedArrayBuffer = typeof win?.SharedArrayBuffer === "function";

    // navigator.deviceMemory is non-standard (Chromium-only); treat undefined as unknown.
    const rawMemory = nav?.deviceMemory;
    const deviceMemoryGb =
        typeof rawMemory === "number" && Number.isFinite(rawMemory) && rawMemory > 0
            ? rawMemory
            : null;

    // Safely probe navigator.storage.estimate() when available.
    let storage = {
        supported: false,
        quotaBytes: null,
        usageBytes: null,
        availableBytes: null,
    };
    if (nav?.storage && typeof nav.storage.estimate === "function") {
        try {
            const estimate = await nav.storage.estimate();
            const quota =
                typeof estimate?.quota === "number" && Number.isFinite(estimate.quota)
                    ? estimate.quota
                    : null;
            const usage =
                typeof estimate?.usage === "number" && Number.isFinite(estimate.usage)
                    ? estimate.usage
                    : null;
            const available =
                quota !== null && usage !== null ? Math.max(0, quota - usage) : null;
            storage = {
                supported: true,
                quotaBytes: quota,
                usageBytes: usage,
                availableBytes: available,
            };
        } catch {
            storage = { supported: false, quotaBytes: null, usageBytes: null, availableBytes: null };
        }
    }

    // Safely probe navigator.gpu and requestAdapter() ONLY (never requestDevice()).
    const hasGpuApi = Boolean(nav?.gpu && typeof nav.gpu.requestAdapter === "function");
    let hasWebGpuAdapter = false;
    let webGpuProbeError = "";
    if (hasGpuApi) {
        try {
            const adapter = await nav.gpu.requestAdapter();
            hasWebGpuAdapter = Boolean(adapter);
        } catch {
            hasWebGpuAdapter = false;
            webGpuProbeError = "WebGPU adapter probe failed.";
        }
    }

    const storageLow =
        storage.availableBytes !== null && storage.availableBytes < MIN_RECOMMENDED_STORAGE_BYTES;
    const memoryLow =
        deviceMemoryGb !== null && deviceMemoryGb < MIN_RECOMMENDED_DEVICE_MEMORY_GB;

    let status;
    const notes = [];

    if (!hasWorker || !hasWebAssembly) {
        status = AI_STATUS.UNSUPPORTED;
        if (!hasWorker) {
            notes.push("Background Web Workers are unavailable in this browser.");
        }
        if (!hasWebAssembly) {
            notes.push("WebAssembly is unavailable in this browser.");
        }
    } else if (hasWebGpuAdapter) {
        if (storageLow || memoryLow) {
            status = AI_STATUS.LIMITED;
            if (storageLow) {
                notes.push(`Low estimated storage (${formatBytes(storage.availableBytes)} free).`);
            }
            if (memoryLow) {
                notes.push(`Reported device memory is ${deviceMemoryGb} GB; larger models may fail or crash.`);
            }
        } else {
            status = AI_STATUS.AVAILABLE_WEBGPU;
        }
    } else {
        if (storageLow || memoryLow) {
            status = AI_STATUS.LIMITED;
            if (storageLow) {
                notes.push(`Low estimated storage (${formatBytes(storage.availableBytes)} free).`);
            }
            if (memoryLow) {
                notes.push(`Reported device memory is ${deviceMemoryGb} GB; CPU/WASM fallback may be slow.`);
            }
        } else {
            status = AI_STATUS.AVAILABLE_WASM;
        }
        notes.push(
            webGpuProbeError || "WebGPU adapter was unavailable; only CPU/WASM fallback may be supported."
        );
    }

    if (deviceMemoryGb === null) {
        notes.push("Device memory could not be estimated by this browser.");
    }
    if (!storage.supported) {
        notes.push("Browser storage quota could not be estimated.");
    }
    if (hasWebAssembly && (!isCrossOriginIsolated || !hasSharedArrayBuffer)) {
        notes.push("Multi-threaded WASM is unavailable without cross-origin isolation; single-threaded fallback applies.");
    }

    return {
        status,
        estimateOnly: true,
        checkedAt: new Date().toISOString(),
        hasWorker,
        hasWebAssembly,
        hasCacheStorage,
        hasGpuApi,
        hasWebGpuAdapter,
        multiThreadWasmEligible: isCrossOriginIsolated && hasSharedArrayBuffer,
        deviceMemoryGb,
        storage,
        lightweightEligible: status === AI_STATUS.AVAILABLE_WEBGPU || status === AI_STATUS.AVAILABLE_WASM || status === AI_STATUS.LIMITED,
        advancedEligible: status === AI_STATUS.AVAILABLE_WEBGPU,
        notes,
    };
}
