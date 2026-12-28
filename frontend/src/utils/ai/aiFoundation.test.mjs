import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import {
    AI_STATUS,
    AI_TIER,
    getAiStatusPresentation,
    isModelReadyStatus,
    loadAiPreferences,
    saveAiPreferences,
    toUserFriendlyAiError,
} from "./aiState.js";
import {
    detectBrowserAiCapabilities,
    formatBytes,
} from "./aiCapabilities.js";
import {
    AI_MODEL_CACHE_PREFIX,
    checkModelStorageEligibility,
    clearAiModelCaches,
    createModelDescriptor,
    createModelLifecycleManager,
} from "./aiModelLifecycle.js";
import { createAiWorkerClient } from "./aiWorkerClient.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));

function createMemoryStorage() {
    const map = new Map();
    return {
        getItem: (k) => (map.has(k) ? map.get(k) : null),
        setItem: (k, v) => map.set(k, String(v)),
        removeItem: (k) => map.delete(k),
    };
}

function createFakeCacheApi(initial = {}) {
    const stores = new Map(Object.entries(initial));
    return {
        keys: async () => Array.from(stores.keys()),
        open: async (name) => {
            if (!stores.has(name)) {
                stores.set(name, []);
            }
            return {
                keys: async () => stores.get(name),
            };
        },
        delete: async (name) => stores.delete(name),
        _stores: stores,
    };
}

test("AI defaults to disabled and never confuses enabled state with model ready", () => {
    const storage = createMemoryStorage();
    assert.deepEqual(loadAiPreferences(storage), {
        enabled: false,
        advancedEnabled: false,
    });
    assert.equal(getAiStatusPresentation(AI_STATUS.NOT_ENABLED).label, "Disabled");
    assert.equal(isModelReadyStatus(AI_STATUS.AVAILABLE_WEBGPU), false);
    assert.equal(isModelReadyStatus(AI_STATUS.MODEL_NOT_DOWNLOADED), false);
    assert.equal(isModelReadyStatus(AI_STATUS.MODEL_READY), true);

    const saved = saveAiPreferences({ enabled: false, advancedEnabled: true }, storage);
    assert.deepEqual(saved, { enabled: false, advancedEnabled: false });
});

test("WebGPU detection returns AVAILABLE_WEBGPU without calling requestDevice", async () => {
    let requestDeviceCalled = false;
    const result = await detectBrowserAiCapabilities({
        window: {
            Worker: function FakeWorker() {},
            WebAssembly: {},
            caches: { open: async () => ({}) },
            crossOriginIsolated: false,
        },
        navigator: {
            gpu: {
                requestAdapter: async () => ({
                    requestDevice: async () => {
                        requestDeviceCalled = true;
                    },
                }),
            },
            storage: {
                estimate: async () => ({ quota: 4 * 1024 ** 3, usage: 512 * 1024 ** 2 }),
            },
            // Intentionally omit deviceMemory to verify safe handling.
        },
    });

    assert.equal(result.status, AI_STATUS.AVAILABLE_WEBGPU);
    assert.equal(result.hasWebGpuAdapter, true);
    assert.equal(result.advancedEligible, true);
    assert.equal(result.deviceMemoryGb, null);
    assert.equal(result.estimateOnly, true);
    assert.equal(requestDeviceCalled, false);
});

test("Missing WebGPU falls back cleanly to AVAILABLE_WASM", async () => {
    const result = await detectBrowserAiCapabilities({
        window: {
            Worker: function FakeWorker() {},
            WebAssembly: {},
            caches: { open: async () => ({}) },
        },
        navigator: {
            storage: {
                estimate: async () => ({ quota: 2 * 1024 ** 3, usage: 100 * 1024 ** 2 }),
            },
        },
    });

    assert.equal(result.status, AI_STATUS.AVAILABLE_WASM);
    assert.equal(result.hasGpuApi, false);
    assert.equal(result.lightweightEligible, true);
    assert.equal(result.advancedEligible, false);
});

test("Unsupported environment (missing Worker or WebAssembly) returns UNSUPPORTED", async () => {
    const noWorker = await detectBrowserAiCapabilities({
        window: { WebAssembly: {} },
        navigator: {},
    });
    assert.equal(noWorker.status, AI_STATUS.UNSUPPORTED);
    assert.equal(noWorker.lightweightEligible, false);

    const noWasm = await detectBrowserAiCapabilities({
        window: { Worker: function FakeWorker() {} },
        navigator: {},
    });
    assert.equal(noWasm.status, AI_STATUS.UNSUPPORTED);
});

test("Low storage or low memory marks environment as LIMITED", async () => {
    const lowStorage = await detectBrowserAiCapabilities({
        window: { Worker: function FakeWorker() {}, WebAssembly: {} },
        navigator: {
            storage: {
                estimate: async () => ({ quota: 100 * 1024 ** 2, usage: 50 * 1024 ** 2 }),
            },
        },
    });
    assert.equal(lowStorage.status, AI_STATUS.LIMITED);

    const lowMem = await detectBrowserAiCapabilities({
        window: { Worker: function FakeWorker() {}, WebAssembly: {} },
        navigator: {
            deviceMemory: 2,
            gpu: { requestAdapter: async () => ({}) },
        },
    });
    assert.equal(lowMem.status, AI_STATUS.LIMITED);
});

test("Storage eligibility rejects downloads larger than estimated free space", () => {
    assert.equal(
        checkModelStorageEligibility(500 * 1024 ** 2, { availableBytes: 200 * 1024 ** 2 }).eligible,
        false
    );
    assert.equal(
        checkModelStorageEligibility(100 * 1024 ** 2, { availableBytes: 500 * 1024 ** 2 }).eligible,
        true
    );
    assert.equal(checkModelStorageEligibility(100, { availableBytes: null }).eligible, true);
    assert.equal(formatBytes(0), "0 B");
    assert.equal(formatBytes(null), "Unavailable");
});

test("Model lifecycle never downloads in Phase 3.2, handles cancel/eviction, and clears only AI caches", async () => {
    const fakeCaches = createFakeCacheApi({
        [`${AI_MODEL_CACHE_PREFIX}demo`]: ["weights.bin"],
        "unrelated-app-cache": ["index.html"],
    });
    const manager = createModelLifecycleManager({ cacheApi: fakeCaches });
    const desc = createModelDescriptor({ id: "demo", name: "Demo", tier: AI_TIER.LIGHTWEIGHT });

    const cached = await manager.inspectCachedModel(desc);
    assert.equal(cached.status, AI_STATUS.MODEL_READY);

    // Phase 3.2 startDownload must NOT fake downloads.
    const refused = await manager.startDownload(desc);
    assert.equal(refused.status, AI_STATUS.ERROR);
    assert.equal(refused.progress, null);

    // Declining/cancelling transitions cleanly to DOWNLOAD_CANCELLED.
    const cancelled = manager.cancelDownload();
    assert.equal(cancelled.status, AI_STATUS.DOWNLOAD_CANCELLED);

    // Clear only deletes rfa-ai-models-* stores.
    const cleared = await clearAiModelCaches(fakeCaches);
    assert.equal(cleared.clearedCount, 1);
    assert.equal(fakeCaches._stores.has("unrelated-app-cache"), true);
    assert.equal(fakeCaches._stores.has(`${AI_MODEL_CACHE_PREFIX}demo`), false);

    // Evicted/missing cache gracefully returns MODEL_NOT_DOWNLOADED.
    const afterEvict = await manager.inspectCachedModel(desc);
    assert.equal(afterEvict.status, AI_STATUS.MODEL_NOT_DOWNLOADED);
});

test("Worker client handles missing Worker, cancellation, error cleanup, and dispose cleanly", async () => {
    const origWorker = globalThis.Worker;
    delete globalThis.Worker;
    try {
        const missing = createAiWorkerClient();
        await assert.rejects(() => missing.init(), /Unable to start the background AI worker/i);
    } finally {
        if (origWorker !== undefined) {
            globalThis.Worker = origWorker;
        }
    }

    let terminated = false;
    class FakeWorker {
        constructor() {
            this.listeners = new Map();
        }
        addEventListener(type, fn) {
            this.listeners.set(type, fn);
        }
        postMessage(msg) {
            if (msg.type === "INIT") {
                setTimeout(() => {
                    this.listeners.get("message")?.({
                        data: { type: "COMPLETE", requestId: msg.requestId, payload: { ready: true } },
                    });
                }, 0);
            } else if (msg.type === "PING") {
                // Intentionally simulate an error event to verify pending rejection & cleanup.
                setTimeout(() => {
                    this.listeners.get("error")?.(new Event("error"));
                }, 0);
            }
        }
        terminate() {
            terminated = true;
        }
    }

    const client = createAiWorkerClient({ WorkerCtor: FakeWorker });
    const initRes = await client.init();
    assert.equal(initRes.ready, true);
    assert.equal(client.isActive(), true);

    await assert.rejects(() => client.ping(), /Unable to start the background AI worker/i);
    assert.equal(terminated, true);
    assert.equal(client.isActive(), false);

    assert.equal(toUserFriendlyAiError("quota exceeded"), "Not enough browser storage is available for AI model caching.");
    assert.equal(toUserFriendlyAiError("aborted"), "The AI operation was cancelled.");
});

test("No AI libraries installed in package.json and worker scaffold imports no AI packages", () => {
    const pkg = JSON.parse(
        fs.readFileSync(path.resolve(__dirname, "../../../package.json"), "utf8")
    );
    const allDeps = { ...(pkg.dependencies || {}), ...(pkg.devDependencies || {}) };
    assert.equal("@mlc-ai/web-llm" in allDeps, false);
    assert.equal("@huggingface/transformers" in allDeps, false);
    assert.equal("onnxruntime-web" in allDeps, false);

    const workerSrc = fs.readFileSync(
        path.resolve(__dirname, "../../workers/aiWorker.js"),
        "utf8"
    );
    assert.equal(/import\s+/.test(workerSrc), false, "Worker scaffold must not import AI libraries");
});
