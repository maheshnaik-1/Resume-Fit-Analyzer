// In-memory access token storage + cross-tab coordination.
// Access tokens are NEVER persisted in localStorage.
export const API_BASE_URL =
    import.meta.env?.VITE_API_BASE_URL || "/api";

const CHANNEL_NAME = "rfa_auth";
const LOCK_NAME = "rfa-auth-refresh";
const SESSION_HINT_KEY = "rfa_has_session";
const FALLBACK_LOCK_KEY = "rfa_refresh_lock";
const FALLBACK_SIGNAL_KEY = "rfa_auth_signal";
const FALLBACK_LOCK_TTL_MS = 5000;
const FALLBACK_LOCK_POLL_MS = 100;
const FALLBACK_LOCK_MAX_WAIT_MS = 3500;
const CONFLICT_RETRY_DELAYS_MS = [150, 300];

let accessToken = null;
let accessTokenExpiresAt = 0;
let lastBroadcastTimestamp = 0;
let lastBroadcastUser = null;
let inFlightRefresh = null;

const authListeners = new Set();
const tabId = `${Date.now()}-${Math.random().toString(36).slice(2)}`;

const channel =
    typeof BroadcastChannel !== "undefined"
        ? new BroadcastChannel(CHANNEL_NAME)
        : null;

function safeLocalStorageGet(key) {
    try {
        return typeof localStorage !== "undefined" ? localStorage.getItem(key) : null;
    } catch {
        return null;
    }
}

function safeLocalStorageSet(key, value) {
    try {
        if (typeof localStorage !== "undefined") {
            localStorage.setItem(key, value);
        }
    } catch {
        // ignore storage errors
    }
}

function safeLocalStorageRemove(key) {
    try {
        if (typeof localStorage !== "undefined") {
            localStorage.removeItem(key);
        }
    } catch {
        // ignore storage errors
    }
}

function notifyListeners(payload) {
    authListeners.forEach((cb) => {
        try {
            cb(payload);
        } catch (err) {
            console.error("Auth listener error", err);
        }
    });
}

function emitFallbackSignal(type) {
    // Only non-secret event metadata is written — NEVER access tokens or user PII.
    safeLocalStorageSet(
        FALLBACK_SIGNAL_KEY,
        JSON.stringify({ type, ts: Date.now(), sender: tabId })
    );
}

if (channel) {
    channel.addEventListener("message", (event) => {
        const msg = event.data;
        if (!msg || typeof msg !== "object") return;

        if (msg.type === "TOKEN_REFRESHED") {
            accessToken = msg.accessToken || null;
            accessTokenExpiresAt = msg.expiresAt || 0;
            lastBroadcastTimestamp = Date.now();
            if (msg.user) {
                lastBroadcastUser = msg.user;
                safeLocalStorageSet(SESSION_HINT_KEY, "true");
            }
            notifyListeners({ type: "TOKEN_REFRESHED", user: msg.user || null });
        } else if (msg.type === "USER_UPDATED" && msg.user) {
            lastBroadcastUser = msg.user;
            notifyListeners({ type: "USER_UPDATED", user: msg.user });
        } else if (msg.type === "LOGOUT") {
            clearInMemoryAuth(false);
            notifyListeners({ type: "LOGOUT" });
        }
    });
}

if (typeof window !== "undefined" && typeof window.addEventListener === "function") {
    window.addEventListener("storage", (event) => {
        if (event.key !== FALLBACK_SIGNAL_KEY || !event.newValue) return;
        try {
            const signal = JSON.parse(event.newValue);
            if (!signal || signal.sender === tabId) return;

            if (signal.type === "LOGOUT") {
                clearInMemoryAuth(false);
                notifyListeners({ type: "LOGOUT" });
            } else if (signal.type === "REFRESHED") {
                // Signal-only (no token placed in localStorage).
                lastBroadcastTimestamp = Math.max(lastBroadcastTimestamp, signal.ts || Date.now());
            }
        } catch {
            // ignore malformed signals
        }
    });
}

export function subscribeAuthEvents(listener) {
    authListeners.add(listener);
    return () => authListeners.delete(listener);
}

export function hasSessionHint() {
    return safeLocalStorageGet(SESSION_HINT_KEY) === "true";
}

export function setSessionToken(token, expiresInSeconds = 900, user = null, broadcast = true) {
    accessToken = token || null;
    accessTokenExpiresAt = token ? Date.now() + expiresInSeconds * 1000 : 0;
    if (user) {
        lastBroadcastUser = user;
    }
    if (token) {
        safeLocalStorageSet(SESSION_HINT_KEY, "true");
    }
    if (broadcast && token) {
        if (channel) {
            channel.postMessage({
                type: "TOKEN_REFRESHED",
                accessToken,
                expiresAt: accessTokenExpiresAt,
                user,
            });
        } else {
            emitFallbackSignal("REFRESHED");
        }
    }
}

export function broadcastUserUpdate(user) {
    if (!user) return;
    lastBroadcastUser = user;
    if (channel) {
        channel.postMessage({
            type: "USER_UPDATED",
            user,
        });
    }
}

export function clearInMemoryAuth(broadcast = true) {
    accessToken = null;
    accessTokenExpiresAt = 0;
    lastBroadcastUser = null;
    safeLocalStorageRemove(SESSION_HINT_KEY);
    safeLocalStorageRemove("loggedIn");
    safeLocalStorageRemove("name");
    safeLocalStorageRemove("userEmail");
    safeLocalStorageRemove("email");
    if (broadcast) {
        if (channel) {
            channel.postMessage({ type: "LOGOUT" });
        } else {
            emitFallbackSignal("LOGOUT");
        }
    }
}

export function encodePathSegment(value) {
    return encodeURIComponent(String(value ?? ""));
}

export function getAccessToken() {
    return accessToken;
}

function isTokenFresh() {
    return Boolean(accessToken) && Date.now() < accessTokenExpiresAt - 10_000;
}

function isAuthFailureStatus(status) {
    return status === 401 || status === 403;
}

function tryAcquireFallbackLock() {
    const now = Date.now();
    const raw = safeLocalStorageGet(FALLBACK_LOCK_KEY);
    if (raw) {
        try {
            const existing = JSON.parse(raw);
            if (existing && existing.expiresAt > now && existing.owner !== tabId) {
                return false;
            }
        } catch {
            // corrupted lock can be overwritten
        }
    }
    safeLocalStorageSet(
        FALLBACK_LOCK_KEY,
        JSON.stringify({ owner: tabId, expiresAt: now + FALLBACK_LOCK_TTL_MS })
    );
    // Re-read to verify ownership against simultaneous contenders.
    const verifyRaw = safeLocalStorageGet(FALLBACK_LOCK_KEY);
    try {
        const verified = verifyRaw ? JSON.parse(verifyRaw) : null;
        return Boolean(verified && verified.owner === tabId);
    } catch {
        return false;
    }
}

function releaseFallbackLock() {
    const raw = safeLocalStorageGet(FALLBACK_LOCK_KEY);
    if (!raw) return;
    try {
        const existing = JSON.parse(raw);
        if (existing && existing.owner === tabId) {
            safeLocalStorageRemove(FALLBACK_LOCK_KEY);
        }
    } catch {
        safeLocalStorageRemove(FALLBACK_LOCK_KEY);
    }
}

async function runWithFallbackLock(fn) {
    const deadline = Date.now() + FALLBACK_LOCK_MAX_WAIT_MS;
    while (!tryAcquireFallbackLock()) {
        if (isTokenFresh()) {
            return { ok: true, accessToken, user: lastBroadcastUser };
        }
        if (Date.now() >= deadline) {
            break;
        }
        await new Promise((resolve) => setTimeout(resolve, FALLBACK_LOCK_POLL_MS));
    }
    try {
        return await fn();
    } finally {
        releaseFallbackLock();
    }
}

async function performRefreshRequest(conflictAttempt = 0) {
    const startTime = Date.now();
    let response;

    try {
        response = await fetch(`${API_BASE_URL}/auth/refresh`, {
            method: "POST",
            credentials: "include",
        });
    } catch {
        // Network failure is transient — preserve existing session state and never broadcast LOGOUT.
        return { ok: false, status: 0, transient: true };
    }

    if (response.status === 409) {
        if (conflictAttempt < CONFLICT_RETRY_DELAYS_MS.length) {
            await new Promise((resolve) =>
                setTimeout(resolve, CONFLICT_RETRY_DELAYS_MS[conflictAttempt])
            );
            if (lastBroadcastTimestamp >= startTime && isTokenFresh()) {
                return { ok: true, accessToken, user: lastBroadcastUser };
            }
            return performRefreshRequest(conflictAttempt + 1);
        }
        // Exhausted conflict retries — treat as transient conflict, DO NOT log out valid sessions.
        return { ok: false, status: 409, transient: true };
    }

    if (isAuthFailureStatus(response.status)) {
        // Genuine authentication/origin failure — clear local session and notify sibling tabs.
        clearInMemoryAuth(true);
        notifyListeners({ type: "LOGOUT" });
        return { ok: false, status: response.status, transient: false };
    }

    if (!response.ok) {
        // Transient server error (429, 500, 502, 503, etc.) — DO NOT destroy valid sessions.
        return { ok: false, status: response.status, transient: true };
    }

    const data = await response.json();
    const user = { name: data.name || "", email: data.email || "" };
    setSessionToken(data.accessToken, data.expiresIn || 900, user, true);
    notifyListeners({ type: "TOKEN_REFRESHED", user });
    return { ok: true, accessToken: data.accessToken, user };
}

export async function refreshAccessToken({ force = false } = {}) {
    if (!force && isTokenFresh()) {
        return { ok: true, accessToken, user: lastBroadcastUser };
    }

    if (inFlightRefresh) {
        return inFlightRefresh;
    }

    const execute = async () => {
        if (!force && isTokenFresh()) {
            return { ok: true, accessToken, user: lastBroadcastUser };
        }
        return performRefreshRequest(0);
    };

    const runWithCrossTabLock = () => {
        if (typeof navigator !== "undefined" && navigator.locks && navigator.locks.request) {
            return navigator.locks.request(LOCK_NAME, execute);
        }
        if (typeof localStorage !== "undefined") {
            return runWithFallbackLock(execute);
        }
        return execute();
    };

    inFlightRefresh = runWithCrossTabLock().finally(() => {
        inFlightRefresh = null;
    });

    return inFlightRefresh;
}

export async function apiFetch(path, options = {}, { retryOn401 = true } = {}) {
    const url = path.startsWith("http") ? path : `${API_BASE_URL}${path}`;
    const headers = new Headers(options.headers || {});

    if (accessToken && !headers.has("Authorization")) {
        headers.set("Authorization", `Bearer ${accessToken}`);
    }

    const response = await fetch(url, {
        ...options,
        headers,
        credentials: options.credentials || "include",
    });

    if (response.status === 401 && retryOn401) {
        const refreshed = await refreshAccessToken({ force: true });
        if (refreshed.ok && refreshed.accessToken) {
            const retryHeaders = new Headers(options.headers || {});
            retryHeaders.set("Authorization", `Bearer ${refreshed.accessToken}`);
            return fetch(url, {
                ...options,
                headers: retryHeaders,
                credentials: options.credentials || "include",
            });
        }
    }

    return response;
}
