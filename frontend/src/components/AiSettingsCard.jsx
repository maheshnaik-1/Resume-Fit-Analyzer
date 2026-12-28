import { useCallback, useEffect, useRef, useState } from "react";
import ConfirmModal from "./ConfirmModal";
import { useToast } from "../context/ToastContext";
import {
    AI_STATUS,
    getAiStatusPresentation,
    loadAiPreferences,
    saveAiPreferences,
    toUserFriendlyAiError,
} from "../utils/ai/aiState";
import {
    detectBrowserAiCapabilities,
    formatBytes,
} from "../utils/ai/aiCapabilities";
import {
    createModelLifecycleManager,
    listAiModelCaches,
} from "../utils/ai/aiModelLifecycle";
import { createAiWorkerClient } from "../utils/ai/aiWorkerClient";
import "../styles/aiSettings.css";

function AiSettingsCard() {
    const { toast } = useToast();
    const [prefs, setPrefs] = useState(() => loadAiPreferences());
    const [capabilityStatus, setCapabilityStatus] = useState(() =>
        prefs.enabled ? AI_STATUS.CHECKING : AI_STATUS.NOT_ENABLED
    );
    const [capabilities, setCapabilities] = useState(null);
    const [modelStatus, setModelStatus] = useState(AI_STATUS.MODEL_NOT_DOWNLOADED);
    const [cachedCount, setCachedCount] = useState(0);
    const [consentOpen, setConsentOpen] = useState(false);
    const [clearCacheOpen, setClearCacheOpen] = useState(false);
    const [workerStatus, setWorkerStatus] = useState("");
    const [workerBusy, setWorkerBusy] = useState(false);

    const lifecycleRef = useRef(null);
    const workerClientRef = useRef(null);
    const mountedRef = useRef(true);

    const getLifecycle = () => {
        if (!lifecycleRef.current) {
            lifecycleRef.current = createModelLifecycleManager();
        }
        return lifecycleRef.current;
    };

    const getWorkerClient = () => {
        if (!workerClientRef.current) {
            workerClientRef.current = createAiWorkerClient();
        }
        return workerClientRef.current;
    };

    const refreshCacheCount = useCallback(async () => {
        const names = await listAiModelCaches();
        if (mountedRef.current) {
            setCachedCount(names.length);
        }
    }, []);

    const runCapabilityCheck = useCallback(async () => {
        setCapabilityStatus(AI_STATUS.CHECKING);
        try {
            const detected = await detectBrowserAiCapabilities();
            if (!mountedRef.current) return;
            setCapabilities(detected);
            setCapabilityStatus(detected.status);
            await refreshCacheCount();
        } catch (err) {
            if (!mountedRef.current) return;
            setCapabilities(null);
            setCapabilityStatus(AI_STATUS.ERROR);
            toast.error(toUserFriendlyAiError(err));
        }
    }, [refreshCacheCount, toast]);

    useEffect(() => {
        let cancelled = false;
        mountedRef.current = true;
        if (prefs.enabled) {
            // Performs a lightweight capability estimate only — NEVER downloads any model.
            (async () => {
                try {
                    const detected = await detectBrowserAiCapabilities();
                    if (cancelled || !mountedRef.current) return;
                    setCapabilities(detected);
                    setCapabilityStatus(detected.status);
                    const names = await listAiModelCaches();
                    if (!cancelled && mountedRef.current) {
                        setCachedCount(names.length);
                    }
                } catch (err) {
                    if (cancelled || !mountedRef.current) return;
                    setCapabilities(null);
                    setCapabilityStatus(AI_STATUS.ERROR);
                    toast.error(toUserFriendlyAiError(err));
                }
            })();
        }
        return () => {
            cancelled = true;
            mountedRef.current = false;
            workerClientRef.current?.dispose();
        };
    }, [prefs.enabled, toast]);

    useEffect(() => {
        if (!consentOpen) return undefined;
        const onKeyDown = (event) => {
            if (event.key === "Escape") {
                event.stopPropagation();
                setConsentOpen(false);
            }
        };
        window.addEventListener("keydown", onKeyDown);
        return () => window.removeEventListener("keydown", onKeyDown);
    }, [consentOpen]);

    const handleToggleAi = () => {
        const nextEnabled = !prefs.enabled;
        const next = saveAiPreferences({
            enabled: nextEnabled,
            advancedEnabled: nextEnabled ? prefs.advancedEnabled : false,
        });
        setPrefs(next);

        if (!nextEnabled) {
            workerClientRef.current?.dispose();
            setWorkerStatus("");
            setCapabilities(null);
            setCapabilityStatus(AI_STATUS.NOT_ENABLED);
            toast.info("Browser AI assistance disabled. Standard ATS analysis remains active.");
        } else {
            setCapabilityStatus(AI_STATUS.CHECKING);
            toast.info("Checking browser AI compatibility (no model will be downloaded).");
        }
    };

    const handleToggleAdvanced = () => {
        if (!prefs.enabled || !capabilities?.advancedEligible) {
            return;
        }
        const next = saveAiPreferences({
            ...prefs,
            advancedEnabled: !prefs.advancedEnabled,
        });
        setPrefs(next);
        toast.info(
            next.advancedEnabled
                ? "Advanced WebGPU AI option enabled. No model has been downloaded."
                : "Advanced WebGPU AI option disabled."
        );
    };

    const handleWorkerCheck = async () => {
        setWorkerBusy(true);
        setWorkerStatus("");
        const client = getWorkerClient();
        try {
            await client.init();
            const pong = await client.ping();
            if (!mountedRef.current) return;
            setWorkerStatus(
                pong?.ok
                    ? "Background worker initialized and responded (no model loaded)."
                    : "Background worker returned an unexpected response."
            );
        } catch (err) {
            if (!mountedRef.current) return;
            setWorkerStatus(toUserFriendlyAiError(err));
        } finally {
            client.dispose();
            if (mountedRef.current) {
                setWorkerBusy(false);
            }
        }
    };

    const handleDeclineConsent = () => {
        setConsentOpen(false);
        setModelStatus(AI_STATUS.DOWNLOAD_CANCELLED);
        toast.info("No model downloaded. All V2.0 ATS analysis features remain fully available.");
    };

    const handleConfirmClearCache = async () => {
        setClearCacheOpen(false);
        const result = await getLifecycle().clearCache();
        setModelStatus(result.state.status);
        await refreshCacheCount();
        if (result.supported) {
            toast.success(
                result.clearedCount > 0
                    ? `Cleared ${result.clearedCount} cached AI model store${result.clearedCount === 1 ? "" : "s"}.`
                    : "No cached AI models were found."
            );
        } else {
            toast.warning("Browser Cache Storage is unavailable in this environment.");
        }
    };

    const capabilityView = getAiStatusPresentation(capabilityStatus);
    const modelView = getAiStatusPresentation(modelStatus);

    return (
        <section className="profile-card ai-settings-card" aria-labelledby="ai-settings-heading">
            <div className="ai-settings-header">
                <div>
                    <h2 id="ai-settings-heading">Browser AI Assistance (Optional)</h2>
                    <p className="profile-card-desc">
                        Future AI coaching runs directly inside your browser using your own device — zero paid APIs,
                        zero software installs, and zero resume data sent to third-party AI servers.
                    </p>
                </div>
                <button
                    type="button"
                    role="switch"
                    aria-checked={prefs.enabled}
                    aria-label="Enable Browser AI Assistance"
                    className={`ai-toggle-switch ${prefs.enabled ? "ai-toggle-on" : ""}`}
                    onClick={handleToggleAi}
                >
                    <span className="ai-toggle-thumb" aria-hidden="true" />
                </button>
            </div>

            <div className="ai-status-row">
                <div className="ai-status-block">
                    <span className="ai-status-label">Compatibility Estimate</span>
                    <span className={`ai-status-badge ai-tone-${capabilityView.tone}`}>
                        {capabilityView.label}
                    </span>
                </div>
                <div className="ai-status-block">
                    <span className="ai-status-label">Model Status</span>
                    <span className={`ai-status-badge ai-tone-${modelView.tone}`}>
                        {modelView.label}
                    </span>
                </div>
            </div>

            <p className="ai-status-desc">{capabilityView.description}</p>

            {prefs.enabled && capabilities && (
                <>
                    <div className="ai-capabilities-grid" aria-label="Detected browser capabilities">
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">WebGPU Adapter</span>
                            <span className="ai-cap-value">
                                {capabilities.hasWebGpuAdapter ? "Detected" : "Unavailable"}
                            </span>
                        </div>
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">WebAssembly</span>
                            <span className="ai-cap-value">
                                {capabilities.hasWebAssembly ? "Available" : "Unavailable"}
                            </span>
                        </div>
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">Web Workers</span>
                            <span className="ai-cap-value">
                                {capabilities.hasWorker ? "Available" : "Unavailable"}
                            </span>
                        </div>
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">Device Memory</span>
                            <span className="ai-cap-value">
                                {capabilities.deviceMemoryGb !== null
                                    ? `${capabilities.deviceMemoryGb} GB (est.)`
                                    : "Not exposed"}
                            </span>
                        </div>
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">Free Browser Storage</span>
                            <span className="ai-cap-value">
                                {capabilities.storage.availableBytes !== null
                                    ? `${formatBytes(capabilities.storage.availableBytes)} (est.)`
                                    : "Not exposed"}
                            </span>
                        </div>
                        <div className="ai-cap-item">
                            <span className="ai-cap-label">Cached Models</span>
                            <span className="ai-cap-value">
                                {cachedCount === 0 ? "None" : `${cachedCount} store${cachedCount === 1 ? "" : "s"}`}
                            </span>
                        </div>
                    </div>

                    {capabilities.notes.length > 0 && (
                        <ul className="ai-notes-list">
                            {capabilities.notes.map((note) => (
                                <li key={note}>{note}</li>
                            ))}
                        </ul>
                    )}

                    <div className="ai-tiers-grid">
                        <div className="ai-tier-box">
                            <div className="ai-tier-title">Lightweight AI (Transformers.js)</div>
                            <p className="ai-tier-desc">
                                Broadest compatibility via WebGPU or CPU/WASM fallback. No model is downloaded until you explicitly confirm in a future phase.
                            </p>
                            <span className="ai-tier-meta">
                                {capabilities.lightweightEligible ? "Eligible (estimate)" : "Unavailable"}
                            </span>
                        </div>
                        <div className="ai-tier-box">
                            <div className="ai-tier-header">
                                <span className="ai-tier-title">Advanced AI (WebLLM)</span>
                                <button
                                    type="button"
                                    role="switch"
                                    aria-checked={prefs.advancedEnabled}
                                    aria-label="Enable Advanced WebGPU AI option"
                                    disabled={!capabilities.advancedEligible}
                                    className={`ai-toggle-switch ai-toggle-sm ${prefs.advancedEnabled ? "ai-toggle-on" : ""}`}
                                    onClick={handleToggleAdvanced}
                                >
                                    <span className="ai-toggle-thumb" aria-hidden="true" />
                                </button>
                            </div>
                            <p className="ai-tier-desc">
                                Optional WebGPU-only generative coaching. Never downloaded just because lightweight AI is enabled.
                            </p>
                            <span className="ai-tier-meta">
                                {capabilities.advancedEligible
                                    ? "WebGPU adapter detected (requires confirmation)"
                                    : "Requires WebGPU adapter"}
                            </span>
                        </div>
                    </div>

                    <div className="ai-actions-row">
                        <button
                            type="button"
                            className="profile-btn profile-btn-secondary"
                            onClick={runCapabilityCheck}
                            disabled={capabilityStatus === AI_STATUS.CHECKING}
                        >
                            {capabilityStatus === AI_STATUS.CHECKING ? "Checking..." : "Re-check Compatibility"}
                        </button>
                        <button
                            type="button"
                            className="profile-btn profile-btn-secondary"
                            onClick={handleWorkerCheck}
                            disabled={workerBusy || !capabilities.hasWorker}
                        >
                            {workerBusy ? "Testing Worker..." : "Test Background Worker"}
                        </button>
                        <button
                            type="button"
                            className="profile-btn profile-btn-secondary"
                            onClick={() => setConsentOpen(true)}
                        >
                            Preview Download Consent
                        </button>
                        <button
                            type="button"
                            className="profile-btn profile-btn-danger-outline"
                            onClick={() => setClearCacheOpen(true)}
                            disabled={!capabilities.hasCacheStorage}
                        >
                            Clear AI Model Cache
                        </button>
                    </div>

                    {workerStatus && (
                        <p className="ai-worker-status" role="status" aria-live="polite">
                            {workerStatus}
                        </p>
                    )}
                </>
            )}

            <p className="ai-privacy-footnote">
                <strong>Privacy &amp; Guarantee:</strong> Enabling AI never downloads models automatically.
                Your resume text, JWT tokens, and refresh tokens are never stored in browser model caches.
                The standard deterministic ATS analyzer works identically with AI turned off.
            </p>

            {consentOpen && (
                <div
                    className="confirm-modal-backdrop"
                    onClick={handleDeclineConsent}
                    role="presentation"
                >
                    <div
                        className="confirm-modal-dialog ai-consent-dialog"
                        role="dialog"
                        aria-modal="true"
                        aria-labelledby="ai-consent-title"
                        aria-describedby="ai-consent-desc"
                        onClick={(e) => e.stopPropagation()}
                    >
                        <h2 id="ai-consent-title" className="confirm-modal-title">
                            AI Model Download Confirmation
                        </h2>
                        <p id="ai-consent-desc" className="confirm-modal-message">
                            Browser AI features require a one-time download of an open-weight model cached inside
                            your browser. Actual model names and download sizes will appear here once Phase 3.3
                            enables verified models. No model is downloaded in Phase 3.2.
                        </p>
                        <div className="confirm-modal-actions">
                            <button
                                type="button"
                                className="confirm-modal-btn confirm-modal-cancel"
                                onClick={handleDeclineConsent}
                            >
                                Decline &amp; Keep Using V2.0
                            </button>
                            <button
                                type="button"
                                className="confirm-modal-btn confirm-modal-primary"
                                disabled
                                title="Model downloads begin in Phase 3.3"
                            >
                                Available in Phase 3.3
                            </button>
                        </div>
                    </div>
                </div>
            )}

            <ConfirmModal
                open={clearCacheOpen}
                title="Clear AI Model Cache?"
                message="This removes only cached browser AI model files (if any exist). Your account, resume history, notifications, and settings will not be affected."
                confirmLabel="Clear Cache"
                cancelLabel="Cancel"
                destructive={true}
                onConfirm={handleConfirmClearCache}
                onCancel={() => setClearCacheOpen(false)}
            />
        </section>
    );
}

export default AiSettingsCard;
