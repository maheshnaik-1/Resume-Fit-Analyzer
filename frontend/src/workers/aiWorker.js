/**
 * Phase 3.2 model-independent Web Worker scaffold.
 *
 * Strictly contains ZERO AI library imports, ZERO model downloads, and performs NO inference.
 * Defines the structured message protocol for future Phase 3.3+ integration outside the main thread.
 */

const WORKER_MSG = {
    INIT: "INIT",
    PING: "PING",
    CANCEL: "CANCEL",
    RUN_TASK: "RUN_TASK",
    DISPOSE: "DISPOSE",
    STATUS: "STATUS",
    PROGRESS: "PROGRESS",
    COMPLETE: "COMPLETE",
    ERROR: "ERROR",
};

let initialized = false;
let activeTaskId = null;

function post(type, payload = {}, requestId = null) {
    self.postMessage({
        type,
        requestId,
        payload,
        timestamp: Date.now(),
    });
}

self.addEventListener("message", (event) => {
    const msg = event?.data;
    if (!msg || typeof msg !== "object" || typeof msg.type !== "string") {
        post(WORKER_MSG.ERROR, {
            code: "INVALID_MESSAGE",
            message: "Malformed message sent to AI worker.",
        });
        return;
    }

    const { type, requestId = null } = msg;

    switch (type) {
        case WORKER_MSG.INIT:
            initialized = true;
            post(
                WORKER_MSG.COMPLETE,
                {
                    ready: true,
                    inferenceEnabled: false,
                    message: "AI worker scaffold initialized (no model loaded).",
                },
                requestId
            );
            break;

        case WORKER_MSG.PING:
            post(
                WORKER_MSG.COMPLETE,
                { ok: true, initialized, inferenceEnabled: false },
                requestId
            );
            break;

        case WORKER_MSG.CANCEL:
            activeTaskId = null;
            post(
                WORKER_MSG.STATUS,
                { state: "CANCELLED", message: "No active AI task to cancel." },
                requestId
            );
            break;

        case WORKER_MSG.RUN_TASK:
            // Honestly report that Phase 3.2 is a scaffold only (no fake inference).
            activeTaskId = requestId;
            post(
                WORKER_MSG.ERROR,
                {
                    code: "NOT_IMPLEMENTED",
                    message: "Browser AI inference is not enabled yet. Standard ATS analysis remains active.",
                },
                requestId
            );
            activeTaskId = null;
            break;

        case WORKER_MSG.DISPOSE:
            activeTaskId = null;
            initialized = false;
            post(
                WORKER_MSG.COMPLETE,
                { disposed: true },
                requestId
            );
            self.close();
            break;

        default:
            post(
                WORKER_MSG.ERROR,
                {
                    code: "UNKNOWN_TYPE",
                    message: `Unsupported worker message type: ${type}`,
                },
                requestId
            );
            break;
    }
});

export { activeTaskId };
