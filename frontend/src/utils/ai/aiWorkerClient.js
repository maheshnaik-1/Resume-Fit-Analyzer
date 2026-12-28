import { toUserFriendlyAiError } from "./aiState.js";

/**
 * Thin client wrapper around the model-independent `aiWorker.js` scaffold.
 * Lazily spawns the worker only when explicitly requested and always supports clean termination.
 */
export function createAiWorkerClient({ WorkerCtor = null } = {}) {
    let worker = null;
    let requestCounter = 0;
    const pending = new Map();

    const rejectAllPending = (message) => {
        for (const [, entry] of pending) {
            entry.reject(new Error(message));
        }
        pending.clear();
    };

    const createDefaultWorker = () => {
        if (typeof Worker === "undefined") {
            throw new Error("Background AI worker is unavailable in this browser.");
        }
        // Keep the literal `new Worker(new URL(...), { type: "module" })` pattern
        // so Vite emits a separate worker asset chunk instead of an inlined data URL.
        return new Worker(
            new URL("../../workers/aiWorker.js", import.meta.url),
            { type: "module" }
        );
    };

    const ensureWorker = () => {
        if (worker) {
            return worker;
        }

        const instance = WorkerCtor
            ? new WorkerCtor("../../workers/aiWorker.js", { type: "module" })
            : createDefaultWorker();

        instance.addEventListener("message", (event) => {
            const msg = event?.data;
            if (!msg || typeof msg !== "object") return;
            const { type, requestId, payload } = msg;

            if (requestId === null || requestId === undefined) return;
            const entry = pending.get(requestId);
            if (!entry) return;

            if (type === "PROGRESS" || type === "STATUS") {
                entry.onProgress?.(payload);
                return;
            }
            pending.delete(requestId);
            if (type === "COMPLETE") {
                entry.resolve(payload);
            } else {
                entry.reject(
                    new Error(toUserFriendlyAiError(payload?.message))
                );
            }
        });

        instance.addEventListener("error", () => {
            rejectAllPending("Unable to start the background AI worker in this browser.");
            if (worker) {
                worker.terminate();
                worker = null;
            }
        });

        worker = instance;
        return worker;
    };

    const send = (type, payload = {}, { onProgress } = {}) => {
        let active;
        try {
            active = ensureWorker();
        } catch (err) {
            return Promise.reject(new Error(toUserFriendlyAiError(err)));
        }

        requestCounter += 1;
        const requestId = `ai-req-${requestCounter}`;

        return new Promise((resolve, reject) => {
            pending.set(requestId, { resolve, reject, onProgress });
            try {
                active.postMessage({ type, requestId, payload });
            } catch (err) {
                pending.delete(requestId);
                reject(new Error(toUserFriendlyAiError(err)));
            }
        });
    };

    const init = () => send("INIT");
    const ping = () => send("PING");
    const cancel = () => {
        if (!worker) {
            return;
        }
        rejectAllPending("The AI operation was cancelled.");
        worker.postMessage({ type: "CANCEL", requestId: null, payload: {} });
    };

    const dispose = () => {
        rejectAllPending("The AI operation was cancelled.");
        if (worker) {
            try {
                worker.terminate();
            } catch {
                // Ignore terminate errors cleanly.
            }
            worker = null;
        }
    };

    return {
        isActive: () => Boolean(worker),
        init,
        ping,
        cancel,
        dispose,
    };
}
