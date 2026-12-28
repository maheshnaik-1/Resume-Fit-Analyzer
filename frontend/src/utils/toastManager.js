export const DEFAULT_TOAST_DURATION = 4000;
export const MAX_VISIBLE_TOASTS = 5;

/**
 * Normalizes toast type to one of the four supported variants.
 */
export function normalizeToastType(type) {
    if (type === "success" || type === "error" || type === "warning" || type === "info") {
        return type;
    }
    return "info";
}

/**
 * Enforces the max toast stack limit, returning the retained list and any evicted IDs
 * so callers can clear evicted timers reliably.
 */
export function enqueueToast(currentToasts, nextToast, maxToasts = MAX_VISIBLE_TOASTS) {
    const combined = [...currentToasts, nextToast];
    if (combined.length <= maxToasts) {
        return { nextToasts: combined, evictedIds: [] };
    }
    const overflow = combined.length - maxToasts;
    const evicted = combined.slice(0, overflow);
    return {
        nextToasts: combined.slice(overflow),
        evictedIds: evicted.map((t) => t.id),
    };
}

/**
 * Computes remaining duration when pausing a toast timer on hover or focus.
 */
export function computeRemainingMs(remainingMs, startedAtMs, nowMs = Date.now()) {
    const elapsed = Math.max(0, nowMs - startedAtMs);
    return Math.max(0, remainingMs - elapsed);
}
