/* eslint-disable react-refresh/only-export-components */
import {
    createContext,
    useContext,
    useState,
    useRef,
    useEffect,
    useCallback,
    useMemo,
} from "react";
import ToastContainer from "../components/Toast";
import {
    DEFAULT_TOAST_DURATION,
    MAX_VISIBLE_TOASTS,
    computeRemainingMs,
    enqueueToast,
    normalizeToastType,
} from "../utils/toastManager";

const ToastContext = createContext(null);

export function ToastProvider({ children }) {
    const [toasts, setToasts] = useState([]);
    const timerMetaRef = useRef(new Map());
    const idCounterRef = useRef(0);

    const clearTimer = useCallback((id) => {
        const meta = timerMetaRef.current.get(id);
        if (meta && meta.timerId) {
            clearTimeout(meta.timerId);
            meta.timerId = null;
        }
    }, []);

    const removeToast = useCallback(
        (id) => {
            clearTimer(id);
            timerMetaRef.current.delete(id);
            setToasts((prev) => prev.filter((t) => t.id !== id));
        },
        [clearTimer]
    );

    const scheduleTimer = useCallback(
        (id, durationMs) => {
            if (!durationMs || durationMs <= 0) return;
            clearTimer(id);
            const startedAt = Date.now();
            const timerId = setTimeout(() => {
                removeToast(id);
            }, durationMs);
            timerMetaRef.current.set(id, {
                timerId,
                remainingMs: durationMs,
                startedAt,
                paused: false,
            });
        },
        [clearTimer, removeToast]
    );

    const pauseToast = useCallback(
        (id) => {
            const meta = timerMetaRef.current.get(id);
            if (!meta || meta.paused) return;
            clearTimer(id);
            meta.remainingMs = computeRemainingMs(meta.remainingMs, meta.startedAt);
            meta.paused = true;
        },
        [clearTimer]
    );

    const resumeToast = useCallback(
        (id) => {
            const meta = timerMetaRef.current.get(id);
            if (!meta || !meta.paused) return;
            meta.paused = false;
            if (meta.remainingMs <= 0) {
                removeToast(id);
                return;
            }
            scheduleTimer(id, meta.remainingMs);
        },
        [removeToast, scheduleTimer]
    );

    const addToast = useCallback(
        (message, type = "info", duration = DEFAULT_TOAST_DURATION) => {
            idCounterRef.current += 1;
            const id = `toast-${Date.now()}-${idCounterRef.current}`;
            const safeType = normalizeToastType(type);

            setToasts((prev) => {
                const { nextToasts, evictedIds } = enqueueToast(
                    prev,
                    { id, message, type: safeType },
                    MAX_VISIBLE_TOASTS
                );
                evictedIds.forEach((evictedId) => {
                    clearTimer(evictedId);
                    timerMetaRef.current.delete(evictedId);
                });
                return nextToasts;
            });

            if (duration && duration > 0) {
                scheduleTimer(id, duration);
            }

            return id;
        },
        [clearTimer, scheduleTimer]
    );

    // Dismiss the most recent toast when Escape is pressed and a toast is visible.
    useEffect(() => {
        if (toasts.length === 0) return undefined;
        const handleKeyDown = (event) => {
            if (event.key === "Escape") {
                const latest = toasts[toasts.length - 1];
                if (latest) {
                    removeToast(latest.id);
                }
            }
        };
        window.addEventListener("keydown", handleKeyDown);
        return () => window.removeEventListener("keydown", handleKeyDown);
    }, [toasts, removeToast]);

    // Clean up all pending timers when provider unmounts.
    useEffect(() => {
        const activeTimers = timerMetaRef.current;
        return () => {
            activeTimers.forEach((meta) => {
                if (meta && meta.timerId) {
                    clearTimeout(meta.timerId);
                }
            });
            activeTimers.clear();
        };
    }, []);

    const toast = useMemo(
        () => ({
            success: (msg, duration) => addToast(msg, "success", duration),
            error: (msg, duration) => addToast(msg, "error", duration),
            warning: (msg, duration) => addToast(msg, "warning", duration),
            info: (msg, duration) => addToast(msg, "info", duration),
            dismiss: (id) => removeToast(id),
        }),
        [addToast, removeToast]
    );

    const value = useMemo(
        () => ({
            toast,
            addToast,
            removeToast,
            success: toast.success,
            error: toast.error,
            warning: toast.warning,
            info: toast.info,
            dismiss: toast.dismiss,
        }),
        [toast, addToast, removeToast]
    );

    return (
        <ToastContext.Provider value={value}>
            {children}
            <ToastContainer
                toasts={toasts}
                onDismiss={removeToast}
                onPause={pauseToast}
                onResume={resumeToast}
            />
        </ToastContext.Provider>
    );
}

export function useToast() {
    const context = useContext(ToastContext);
    if (!context) {
        throw new Error("useToast must be used within a ToastProvider");
    }
    return context;
}

export default ToastContext;
