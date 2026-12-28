/**
 * Safely resolves a post-login redirect destination from router state,
 * blocking external URLs and protocol-relative open redirects (e.g. "//evil.com").
 */
export function getSafeRedirectPath(locationState, fallback = "/dashboard") {
    const from = locationState?.from;
    let candidate = "";

    if (typeof from === "string") {
        candidate = from;
    } else if (from && typeof from === "object" && typeof from.pathname === "string") {
        candidate = `${from.pathname}${from.search || ""}${from.hash || ""}`;
    }

    if (!candidate.startsWith("/") || candidate.startsWith("//")) {
        return fallback;
    }

    if (candidate === "/login" || candidate === "/signup" || candidate === "/") {
        return fallback;
    }

    return candidate;
}
