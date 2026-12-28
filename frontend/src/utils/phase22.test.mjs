import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

import { getSafeRedirectPath } from "./authRedirect.js";
import {
    MAX_VISIBLE_TOASTS,
    computeRemainingMs,
    enqueueToast,
    normalizeToastType,
} from "./toastManager.js";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const SRC_ROOT = path.resolve(__dirname, "..");

function collectSourceFiles(dir) {
    const entries = fs.readdirSync(dir, { withFileTypes: true });
    const out = [];
    for (const entry of entries) {
        const full = path.join(dir, entry.name);
        if (entry.isDirectory()) {
            out.push(...collectSourceFiles(full));
        } else if (/\.(js|jsx)$/.test(entry.name)) {
            out.push(full);
        }
    }
    return out;
}

test("getSafeRedirectPath allows valid internal routes and blocks open redirects", () => {
    assert.equal(getSafeRedirectPath({ from: { pathname: "/history", search: "?sort=highest" } }), "/history?sort=highest");
    assert.equal(getSafeRedirectPath({ from: "/dashboard" }), "/dashboard");
    assert.equal(getSafeRedirectPath({ from: "//evil.com/phish" }), "/dashboard");
    assert.equal(getSafeRedirectPath({ from: "https://evil.com" }), "/dashboard");
    assert.equal(getSafeRedirectPath({ from: "/login" }), "/dashboard");
    assert.equal(getSafeRedirectPath({ from: "/signup" }), "/dashboard");
    assert.equal(getSafeRedirectPath(null), "/dashboard");
    assert.equal(getSafeRedirectPath(undefined, "/home"), "/home");
});

test("toastManager normalizes types, enforces max visible cap, and reports evicted IDs", () => {
    assert.equal(normalizeToastType("success"), "success");
    assert.equal(normalizeToastType("error"), "error");
    assert.equal(normalizeToastType("warning"), "warning");
    assert.equal(normalizeToastType("info"), "info");
    assert.equal(normalizeToastType("unknown"), "info");

    let list = [];
    for (let i = 1; i <= MAX_VISIBLE_TOASTS; i += 1) {
        const res = enqueueToast(list, { id: `t${i}`, message: `m${i}`, type: "info" });
        list = res.nextToasts;
        assert.deepEqual(res.evictedIds, []);
    }
    assert.equal(list.length, MAX_VISIBLE_TOASTS);

    const overflowRes = enqueueToast(list, { id: "t6", message: "m6", type: "warning" });
    assert.equal(overflowRes.nextToasts.length, MAX_VISIBLE_TOASTS);
    assert.deepEqual(overflowRes.evictedIds, ["t1"]);
    assert.equal(overflowRes.nextToasts[overflowRes.nextToasts.length - 1].id, "t6");
});

test("toastManager computeRemainingMs pauses accurately and clamps at zero", () => {
    assert.equal(computeRemainingMs(4000, 1000, 2500), 2500);
    assert.equal(computeRemainingMs(4000, 1000, 7000), 0);
    assert.equal(computeRemainingMs(4000, 5000, 4000), 4000);
});

test("Static hygiene: no native alert/confirm, no raw fetch outside api.js, no auth localStorage reads outside api.js/AuthContext", () => {
    const files = collectSourceFiles(SRC_ROOT);
    assert.ok(files.length > 0);

    for (const file of files) {
        const rel = path.relative(SRC_ROOT, file).replace(/\\/g, "/");
        const content = fs.readFileSync(file, "utf8");

        assert.equal(
            /\b(alert|window\.confirm|confirm)\s*\(/.test(content),
            false,
            `Unexpected native alert/confirm call found in ${rel}`
        );

        if (rel !== "utils/api.js") {
            assert.equal(
                /\bfetch\s*\(/.test(content),
                false,
                `Raw fetch() found outside utils/api.js in ${rel}`
            );
        }

        if (rel !== "utils/api.js" && rel !== "context/AuthContext.jsx") {
            assert.equal(
                /localStorage\.(getItem|setItem|removeItem)\s*\(\s*["'](loggedIn|user|userEmail|name|email|loginEmail|accessToken|refreshToken)["']/.test(content),
                false,
                `Direct auth localStorage access found in ${rel}`
            );
        }

        assert.equal(
            /sessionStorage/.test(content),
            false,
            `Unexpected sessionStorage usage found in ${rel}`
        );
    }
});
