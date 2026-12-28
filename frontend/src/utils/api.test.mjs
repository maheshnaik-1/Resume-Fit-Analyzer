import test from "node:test";
import assert from "node:assert/strict";

function createMockLocalStorage() {
    const store = new Map();
    return {
        store,
        getItem: (k) => (store.has(k) ? store.get(k) : null),
        setItem: (k, v) => store.set(k, String(v)),
        removeItem: (k) => store.delete(k),
        clear: () => store.clear(),
    };
}

function installBrowserEnv({ withBroadcastChannel = false, withWebLocks = false } = {}) {
    const storage = createMockLocalStorage();
    const listeners = new Set();

    globalThis.localStorage = storage;
    globalThis.window = {
        addEventListener: (type, fn) => {
            if (type === "storage") listeners.add(fn);
        },
        removeEventListener: (type, fn) => {
            if (type === "storage") listeners.delete(fn);
        },
    };

    if (!withBroadcastChannel) {
        delete globalThis.BroadcastChannel;
    }

    if (!withWebLocks) {
        Object.defineProperty(globalThis, "navigator", {
            configurable: true,
            value: {},
        });
    }

    return { storage, listeners };
}

async function importFreshApi() {
    const cacheBust = `?t=${Date.now()}-${Math.random()}`;
    return import(`./api.js${cacheBust}`);
}

test("409 refresh exhaustion returns transient failure and does NOT clear session or emit LOGOUT", async () => {
    const { storage } = installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("initial-token", 900, { name: "Alice", email: "alice@test.com" }, false);
    const events = [];
    api.subscribeAuthEvents((ev) => events.push(ev));

    let calls = 0;
    globalThis.fetch = async () => {
        calls += 1;
        return new Response(JSON.stringify({ detail: "Rotation in progress" }), {
            status: 409,
            headers: { "Content-Type": "application/json" },
        });
    };

    const result = await api.refreshAccessToken({ force: true });
    assert.equal(result.ok, false);
    assert.equal(result.status, 409);
    assert.equal(result.transient, true);
    assert.ok(calls >= 2, "Should retry transient 409 conflict before giving up");
    assert.equal(api.hasSessionHint(), true, "Session hint must NOT be cleared on 409");
    assert.equal(events.some((e) => e.type === "LOGOUT"), false, "Must NOT emit LOGOUT on 409");
    assert.equal(storage.getItem("rfa_auth_signal"), null, "Must NOT broadcast LOGOUT signal on 409");
});

test("500, 429, and network failures are treated as transient and NEVER clear session or emit LOGOUT", async () => {
    installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("still-valid-token", 900, { name: "Alice", email: "alice@test.com" }, false);
    const events = [];
    api.subscribeAuthEvents((ev) => events.push(ev));

    for (const status of [429, 500, 502, 503]) {
        globalThis.fetch = async () => new Response("error", { status });
        const result = await api.refreshAccessToken({ force: true });
        assert.equal(result.ok, false);
        assert.equal(result.status, status);
        assert.equal(result.transient, true);
        assert.equal(api.hasSessionHint(), true);
    }

    globalThis.fetch = async () => {
        throw new TypeError("Failed to fetch");
    };
    const netResult = await api.refreshAccessToken({ force: true });
    assert.equal(netResult.ok, false);
    assert.equal(netResult.status, 0);
    assert.equal(netResult.transient, true);
    assert.equal(api.hasSessionHint(), true);
    assert.equal(events.some((e) => e.type === "LOGOUT"), false);
});

test("401 and 403 refresh failures clear auth state and emit LOGOUT without storing tokens in localStorage", async () => {
    const { storage } = installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });

    for (const status of [401, 403]) {
        const api = await importFreshApi();
        api.setSessionToken("secret-jwt-value", 900, { name: "Alice", email: "alice@test.com" }, true);

        // Verify access token is NEVER written to localStorage fallback signal
        for (const val of storage.store.values()) {
            assert.equal(val.includes("secret-jwt-value"), false, "Access token must NEVER appear in localStorage");
        }

        const events = [];
        api.subscribeAuthEvents((ev) => events.push(ev));

        globalThis.fetch = async () => new Response(JSON.stringify({ detail: "Unauthorized" }), { status });
        const result = await api.refreshAccessToken({ force: true });

        assert.equal(result.ok, false);
        assert.equal(result.status, status);
        assert.equal(result.transient, false);
        assert.equal(api.hasSessionHint(), false);
        assert.equal(api.getAccessToken(), null);
        assert.equal(events.some((e) => e.type === "LOGOUT"), true);
    }
});

test("apiFetch refreshes once on 401 and retries original request with new Bearer token", async () => {
    installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("expired-token", 900, { name: "Alice", email: "alice@test.com" }, false);

    const seenAuthHeaders = [];
    globalThis.fetch = async (url, init = {}) => {
        if (String(url).endsWith("/auth/refresh")) {
            return new Response(
                JSON.stringify({
                    accessToken: "fresh-jwt-token",
                    expiresIn: 900,
                    name: "Alice",
                    email: "alice@test.com",
                }),
                { status: 200, headers: { "Content-Type": "application/json" } }
            );
        }
        const headers = new Headers(init.headers);
        seenAuthHeaders.push(headers.get("Authorization"));
        if (seenAuthHeaders.length === 1) {
            return new Response(JSON.stringify({ detail: "Expired" }), { status: 401 });
        }
        return new Response(JSON.stringify([]), { status: 200 });
    };

    const res = await api.apiFetch("/history");
    assert.equal(res.status, 200);
    assert.deepEqual(seenAuthHeaders, ["Bearer expired-token", "Bearer fresh-jwt-token"]);
});

test("concurrent 401 responses share a single refresh call and both retry with the fresh token", async () => {
    installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("stale-token", 900, { name: "Alice", email: "alice@test.com" }, false);

    let refreshCalls = 0;
    const retriedAuth = [];
    const perEndpointAttempts = new Map();

    globalThis.fetch = async (url, init = {}) => {
        const u = String(url);
        if (u.endsWith("/auth/refresh")) {
            refreshCalls += 1;
            await new Promise((r) => setTimeout(r, 30));
            return new Response(
                JSON.stringify({
                    accessToken: "shared-fresh-token",
                    expiresIn: 900,
                    name: "Alice",
                    email: "alice@test.com",
                }),
                { status: 200, headers: { "Content-Type": "application/json" } }
            );
        }
        const count = (perEndpointAttempts.get(u) || 0) + 1;
        perEndpointAttempts.set(u, count);
        if (count === 1) {
            return new Response(JSON.stringify({ detail: "Expired" }), { status: 401 });
        }
        const headers = new Headers(init.headers);
        retriedAuth.push(headers.get("Authorization"));
        return new Response(JSON.stringify({ ok: true }), { status: 200 });
    };

    const [r1, r2] = await Promise.all([
        api.apiFetch("/history"),
        api.apiFetch("/dashboard-stats"),
    ]);

    assert.equal(r1.status, 200);
    assert.equal(r2.status, 200);
    assert.equal(refreshCalls, 1, "Concurrent 401s must share one refresh request");
    assert.deepEqual(retriedAuth, ["Bearer shared-fresh-token", "Bearer shared-fresh-token"]);
});

test("403 response is NOT retried and does NOT trigger refresh or logout", async () => {
    installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("valid-token", 900, { name: "Alice", email: "alice@test.com" }, false);
    const events = [];
    api.subscribeAuthEvents((ev) => events.push(ev));

    let refreshCalls = 0;
    let targetCalls = 0;
    globalThis.fetch = async (url) => {
        if (String(url).endsWith("/auth/refresh")) {
            refreshCalls += 1;
            return new Response("unexpected", { status: 500 });
        }
        targetCalls += 1;
        return new Response(JSON.stringify({ detail: "Forbidden" }), { status: 403 });
    };

    const res = await api.apiFetch("/history/other@example.com");
    assert.equal(res.status, 403);
    assert.equal(targetCalls, 1, "403 must not retry");
    assert.equal(refreshCalls, 0, "403 must not trigger refresh");
    assert.equal(api.getAccessToken(), "valid-token", "403 must preserve current session");
    assert.equal(events.some((e) => e.type === "LOGOUT"), false);
});

test("encodePathSegment safely encodes emails and special characters", async () => {
    installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();
    assert.equal(api.encodePathSegment("a+b@example.com"), "a%2Bb%40example.com");
    assert.equal(api.encodePathSegment("123/456"), "123%2F456");
});

test("storage event LOGOUT fallback clears in-memory auth without BroadcastChannel", async () => {
    const { listeners } = installBrowserEnv({ withBroadcastChannel: false, withWebLocks: false });
    const api = await importFreshApi();

    api.setSessionToken("mem-token", 900, { name: "Alice", email: "alice@test.com" }, false);
    const events = [];
    api.subscribeAuthEvents((ev) => events.push(ev));

    const payload = JSON.stringify({ type: "LOGOUT", ts: Date.now(), sender: "other-tab" });
    for (const fn of listeners) {
        fn({ key: "rfa_auth_signal", newValue: payload });
    }

    assert.equal(api.getAccessToken(), null);
    assert.equal(api.hasSessionHint(), false);
    assert.equal(events.some((e) => e.type === "LOGOUT"), true);
});
