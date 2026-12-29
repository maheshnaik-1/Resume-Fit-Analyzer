import "../styles/Home.css";
import { useState, useEffect, useRef, useCallback, useMemo } from "react";
import { useNavigate, useLocation, useSearchParams } from "react-router-dom";
import { jobDescriptions, companyRoles } from "../jobData";
import NotificationPopup from "../components/NotificationPopup";
import ProfileMenu from "../components/ProfileMenu";
import ConfirmModal from "../components/ConfirmModal";
import StatsCards from "../components/StatsCards";
import useResumeAnalysis from "../hooks/useResumeAnalysis";
import ATSChart from "../components/ATSChart";
import CompanyChart from "../components/CompanyChart";
import RoleChart from "../components/RoleChart";
import DashboardBody from "../components/DashboardBody";
import Footer from "../components/Footer";
import { apiFetch, encodePathSegment } from "../utils/api";
import {
    broadcastNotificationsUpdated,
    isNotificationUnread,
    mergeNotificationPages,
    resolveCatalogSetup,
    resolveNotificationHistoryTarget,
    subscribeNotificationsUpdated,
} from "../utils/notificationUtils";
import {
    createPreviewRequestGuard,
    evaluateUrlAnalysisLoad,
    extractInitialDashboardPreview,
    resolveAuthoritativePreviewMeta,
} from "../utils/previewState";
import { useTheme } from "../context/ThemeContext";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";

function Dashboard() {
    const { isDark, toggleTheme } = useTheme();
    const { logout, user } = useAuth();
    const { toast } = useToast();
    const location = useLocation();
    const navigate = useNavigate();
    const [searchParams, setSearchParams] = useSearchParams();
    const analysisIdQuery = searchParams.get("analysisId");
    const [showResults, setShowResults] = useState(false);
    const [file, setFile] = useState(() => {
        const fileName = location.state?.dashboardState?.fileName;
        return fileName ? { name: fileName } : null;
    });
    const [jobDescription, setJobDescription] = useState("");
    const [includeEvidence, setIncludeEvidence] = useState(false);
    const [company, setCompany] = useState(
        () => location.state?.dashboardState?.company || ""
    );
    const [role, setRole] = useState(
        () => location.state?.dashboardState?.role || ""
    );
    const [showProfileMenu, setShowProfileMenu] = useState(false);
    const [requiredSkills, setRequiredSkills] = useState(
        () => location.state?.dashboardState?.requiredSkills || []
    );
    const initialPreview = useMemo(
        () => extractInitialDashboardPreview(location.state, analysisIdQuery),
        // Run once on mount to seed initial state from route navigation.
        // eslint-disable-next-line react-hooks/exhaustive-deps
        []
    );
    const [isHistoryPreview, setIsHistoryPreview] = useState(
        initialPreview.isHistoryPreview
    );
    const [previewMeta, setPreviewMeta] = useState(
        initialPreview.previewMeta
    );
    const lastHandledUrlIdRef = useRef(initialPreview.lastHandledUrlId);
    const requestGuardRef = useRef(createPreviewRequestGuard());

    useEffect(() => {
        const guard = requestGuardRef.current;
        return () => {
            guard.cancel();
        };
    }, []);

    useEffect(() => {
        const navigation =
            performance.getEntriesByType("navigation")[0];

        if (navigation?.type === "reload" && !analysisIdQuery) {
            window.history.replaceState(
                { use: null },
                "",
                window.location.pathname
            );
        }
    }, [analysisIdQuery]);
    const [history, setHistory] = useState([]);
    const fileInputRef = useRef(null);
    const [showNotifications, setShowNotifications] = useState(false);
    const profileMenuRef = useRef(null);
    const profileBtnRef = useRef(null);
    const notificationRef = useRef(null);
    const notificationBtnRef = useRef(null);
    const [notifications, setNotifications] = useState([]);
    const [unreadCount, setUnreadCount] = useState(0);
    const [totalNotificationsCount, setTotalNotificationsCount] = useState(0);
    const [hasMoreNotifications, setHasMoreNotifications] = useState(false);
    const [notificationsLoading, setNotificationsLoading] = useState(false);
    const [notificationsLoadingMore, setNotificationsLoadingMore] = useState(false);
    const [notificationsError, setNotificationsError] = useState("");
    const [notificationsBusyAll, setNotificationsBusyAll] = useState(false);
    const [busyNotificationIds, setBusyNotificationIds] = useState({});
    const [clearAllConfirmOpen, setClearAllConfirmOpen] = useState(false);
    const NOTIFICATIONS_PAGE_SIZE = 10;

    useEffect(() => {
        function handleClickOutside(event) {
            const clickedProfile =
                profileMenuRef.current?.contains(event.target) ||
                profileBtnRef.current?.contains(event.target);

            if (!clickedProfile) {
                setShowProfileMenu(false);
            }

            if (clearAllConfirmOpen) {
                return;
            }

            const clickedNotification =
                notificationRef.current?.contains(event.target) ||
                notificationBtnRef.current?.contains(event.target);

            if (!clickedNotification) {
                setShowNotifications(false);
            }
        }

        function handleEscape(event) {
            if (event.key === "Escape") {
                if (clearAllConfirmOpen) {
                    return;
                }
                setShowProfileMenu(false);
                setShowNotifications(false);
            }
        }

        document.addEventListener("mousedown", handleClickOutside);
        window.addEventListener("keydown", handleEscape);

        return () => {
            document.removeEventListener("mousedown", handleClickOutside);
            window.removeEventListener("keydown", handleEscape);
        };
    }, [clearAllConfirmOpen]);

  const [analytics, setAnalytics] = useState(null);
  const [stats, setStats] = useState({
    total_analyses: 0,
    highest_score: 0,
    average_score: 0,
    companies: 0,
  });

  const fetchHistory = async () => {
      try {
          const response = await apiFetch("/history");

          if (!response.ok) return;

          const data = await response.json();

          if (Array.isArray(data)) {
              setHistory(data);
          }

      } catch (error) {

          console.log(error);

      }
  };

  const fetchDashboardStats = async () => {
    try {
      const [statsRes, analyticsRes] = await Promise.all([
        apiFetch("/dashboard-stats"),
        apiFetch("/dashboard-analytics"),
      ]);

      if (statsRes.ok) {
        const data = await statsRes.json();
        if (data && typeof data === "object" && "total_analyses" in data) {
          setStats(data);
        }
      }

      if (analyticsRes.ok) {
        const analyticsData = await analyticsRes.json();
        if (analyticsData && typeof analyticsData === "object") {
          setAnalytics(analyticsData);
        }
      }
    } catch (error) {
      console.log(error);
    }
  };

    const fetchNotifications = useCallback(async ({ reset = true, offset = 0 } = {}) => {
        if (reset) {
            setNotificationsLoading(true);
            setNotificationsError("");
        } else {
            setNotificationsLoadingMore(true);
            setNotificationsError("");
        }

        try {
            const response = await apiFetch(
                `/notifications/page?limit=${NOTIFICATIONS_PAGE_SIZE}&offset=${offset}`
            );
            const data = await response.json().catch(() => null);

            if (!response.ok || !data || !Array.isArray(data.items)) {
                setNotificationsError(
                    data?.detail || "Unable to load notifications."
                );
                return;
            }

            setNotifications((prev) =>
                reset ? data.items : mergeNotificationPages(prev, data.items)
            );
            setUnreadCount(Number(data.unread_count) || 0);
            setTotalNotificationsCount(Number(data.total_count) || 0);
            setHasMoreNotifications(Boolean(data.has_more));
        } catch {
            setNotificationsError("Unable to load notifications.");
        } finally {
            if (reset) {
                setNotificationsLoading(false);
            } else {
                setNotificationsLoadingMore(false);
            }
        }
    }, [NOTIFICATIONS_PAGE_SIZE]);

    const handlePostAnalysisNotifications = useCallback(async () => {
        await fetchNotifications({ reset: true, offset: 0 });
        broadcastNotificationsUpdated();
    }, [fetchNotifications]);

    const setAnalysisIdInUrl = useCallback(
        (id) => {
            setSearchParams(
                (prev) => {
                    const next = new URLSearchParams(prev);
                    if (id === null || id === undefined) {
                        next.delete("analysisId");
                    } else {
                        next.set("analysisId", String(id));
                    }
                    return next;
                },
                { replace: true }
            );
        },
        [setSearchParams]
    );

    const handleSetHistoryPreview = useCallback(
        (nextPreview) => {
            setIsHistoryPreview(nextPreview);
            if (!nextPreview) {
                requestGuardRef.current.cancel();
                setPreviewMeta(null);
                setAnalysisIdInUrl(null);
            }
        },
        [setAnalysisIdInUrl]
    );

    const handleMarkNotificationRead = async (item, { silent = false } = {}) => {
        if (!item || item.id === null || item.id === undefined) return;
        const id = item.id;
        setBusyNotificationIds((prev) => ({ ...prev, [id]: true }));
        try {
            const response = await apiFetch(
                `/notifications/${encodePathSegment(id)}/read`,
                { method: "PATCH" }
            );
            const data = await response.json().catch(() => null);

            if (!response.ok) {
                if (!silent) {
                    toast.error(data?.detail || "Unable to mark notification as read.");
                }
                return;
            }

            setNotifications((prev) =>
                prev.map((n) => (n.id === id ? { ...n, is_read: 1 } : n))
            );
            if (data && typeof data.unread_count === "number") {
                setUnreadCount(data.unread_count);
            }
            broadcastNotificationsUpdated();
        } catch {
            if (!silent) {
                toast.error("Unable to mark notification as read.");
            }
        } finally {
            setBusyNotificationIds((prev) => {
                const next = { ...prev };
                delete next[id];
                return next;
            });
        }
    };

    const handleMarkAllNotificationsRead = async () => {
        setNotificationsBusyAll(true);
        try {
            const response = await apiFetch("/notifications/read", {
                method: "POST",
            });
            const data = await response.json().catch(() => null);

            if (!response.ok) {
                toast.error(data?.detail || "Unable to mark notifications as read.");
                return;
            }

            setNotifications((prev) => prev.map((n) => ({ ...n, is_read: 1 })));
            setUnreadCount(0);
            broadcastNotificationsUpdated();
            toast.success(
                data?.updated_count > 0
                    ? `Marked ${data.updated_count} notification${data.updated_count === 1 ? "" : "s"} as read.`
                    : "All notifications are already read."
            );
        } catch {
            toast.error("Unable to mark notifications as read.");
        } finally {
            setNotificationsBusyAll(false);
        }
    };

    const handleDeleteNotification = async (item) => {
        if (!item || item.id === null || item.id === undefined) return;
        const id = item.id;
        setBusyNotificationIds((prev) => ({ ...prev, [id]: true }));
        try {
            const response = await apiFetch(
                `/notifications/${encodePathSegment(id)}`,
                { method: "DELETE" }
            );
            const data = await response.json().catch(() => null);

            if (!response.ok) {
                toast.error(data?.detail || "Unable to delete notification.");
                return;
            }

            const nextTotal = Math.max(0, totalNotificationsCount - 1);
            const nextLength = Math.max(0, notifications.filter((n) => n.id !== id).length);
            setNotifications((prev) => prev.filter((n) => n.id !== id));
            setTotalNotificationsCount(nextTotal);
            setHasMoreNotifications(nextLength < nextTotal);
            if (data && typeof data.unread_count === "number") {
                setUnreadCount(data.unread_count);
            }
            broadcastNotificationsUpdated();
        } catch {
            toast.error("Unable to delete notification.");
        } finally {
            setBusyNotificationIds((prev) => {
                const next = { ...prev };
                delete next[id];
                return next;
            });
        }
    };

    const handleClearAllNotifications = async () => {
        setNotificationsBusyAll(true);
        try {
            const response = await apiFetch("/notifications", {
                method: "DELETE",
            });
            const data = await response.json().catch(() => null);

            if (!response.ok) {
                toast.error(data?.detail || "Unable to clear notifications.");
                return;
            }

            setNotifications([]);
            setUnreadCount(0);
            setTotalNotificationsCount(0);
            setHasMoreNotifications(false);
            setClearAllConfirmOpen(false);
            broadcastNotificationsUpdated();
            toast.success("All notifications cleared.");
        } catch {
            toast.error("Unable to clear notifications.");
        } finally {
            setNotificationsBusyAll(false);
        }
    };

    const handleLoadMoreNotifications = () => {
        if (notificationsLoadingMore || !hasMoreNotifications) return;
        fetchNotifications({ reset: false, offset: notifications.length });
    };

    const handleNotificationClick = async (item) => {
        if (!item || item.type !== "analysis") return;

        // Abort any older in-flight preview fetch so stale responses can never overwrite this click.
        const { seq, signal } = requestGuardRef.current.begin();

        let currentHistory = history;
        let target = resolveNotificationHistoryTarget(item, currentHistory);

        // Only fetch history list when resolving a legacy notification without history_id.
        if (target.mode === "legacy" && (!currentHistory || currentHistory.length === 0)) {
            try {
                const response = await apiFetch("/history", { signal });
                if (!requestGuardRef.current.isCurrent(seq, signal)) return;
                if (response.ok) {
                    const data = await response.json();
                    if (!requestGuardRef.current.isCurrent(seq, signal)) return;
                    if (Array.isArray(data)) {
                        currentHistory = data;
                        setHistory(data);
                        target = resolveNotificationHistoryTarget(item, currentHistory);
                    }
                }
            } catch (err) {
                if (err?.name === "AbortError" || !requestGuardRef.current.isCurrent(seq, signal)) {
                    return;
                }
                console.error("Failed to load history for notification click", err);
            }
        }

        if (!requestGuardRef.current.isCurrent(seq, signal)) return;

        if (!target.historyId) {
            toast.error(
                target.mode === "direct"
                    ? "This analysis record is no longer available."
                    : "No matching analysis record found for this notification."
            );
            return;
        }

        try {
            const response = await apiFetch(
                `/history/result/${encodePathSegment(target.historyId)}`,
                { signal }
            );
            if (!requestGuardRef.current.isCurrent(seq, signal)) return;
            const data = await response.json().catch(() => ({}));
            if (!requestGuardRef.current.isCurrent(seq, signal)) return;

            if (!response.ok) {
                if (target.mode === "direct" && response.status === 404) {
                    toast.error("This analysis record is no longer available.");
                } else {
                    toast.error(data.detail || "Unable to load saved analysis.");
                }
                return;
            }

            // Fresh metadata strictly from the selected analysis (no leak from previous preview).
            const matchedHistory = currentHistory.find((h) => h.id === target.historyId) || null;
            const nextMeta = resolveAuthoritativePreviewMeta({
                historyId: target.historyId,
                resultData: data,
                matchedHistory,
                notificationItem: item,
            });

            // Record lastHandledUrlId BEFORE updating the URL so the URL effect skips a duplicate fetch.
            lastHandledUrlIdRef.current = target.historyId;
            setResult(data);
            setIsHistoryPreview(true);
            setPreviewMeta(nextMeta);
            setAnalysisIdInUrl(target.historyId);
            setShowNotifications(false);

            // Mark the clicked unread notification as read (server-confirmed).
            if (isNotificationUnread(item) && item.id !== null && item.id !== undefined) {
                handleMarkNotificationRead(item, { silent: true });
            }
        } catch (error) {
            if (error?.name === "AbortError" || !requestGuardRef.current.isCurrent(seq, signal)) {
                return;
            }
            console.error("Error loading notification analysis result", error);
            toast.error("Unable to load saved analysis.");
        }
    };

    const initialResult = initialPreview.result;

    const {
        loading,
        loadingStep,
        result,
        setResult,
        successMessage,
        analyzeResume,
    } = useResumeAnalysis({
        initialResult,
        file,
        setFile,
        company,
        role,
        jobDescription,
        includeEvidence,
        fileInputRef,
        fetchHistory,
        fetchDashboardStats,
        fetchNotifications: handlePostAnalysisNotifications,
        setIsHistoryPreview: handleSetHistoryPreview,
    });

    const effectivePreviewMeta = useMemo(() => {
        if (!isHistoryPreview) {
            return null;
        }
        const matched =
            previewMeta?.historyId != null
                ? history.find((h) => h.id === previewMeta.historyId) || null
                : null;
        return resolveAuthoritativePreviewMeta({
            historyId: previewMeta?.historyId ?? null,
            resultData: result,
            matchedHistory: matched || (previewMeta ? {
                id: previewMeta.historyId,
                company: previewMeta.company,
                role: previewMeta.role,
                analyzed_at: previewMeta.analyzedAt,
            } : null),
        });
    }, [isHistoryPreview, previewMeta, result, history]);

    const handleClosePreview = useCallback(() => {
        // Cancel any in-flight preview fetch so it cannot reopen after closing.
        requestGuardRef.current.cancel();
        // Keep lastHandledUrlIdRef as-is until the URL effect observes `analysisIdQuery === null`,
        // preventing any intermediate render from re-fetching the just-closed ID.
        setResult(null);
        setIsHistoryPreview(false);
        setPreviewMeta(null);
        setAnalysisIdInUrl(null);
    }, [setAnalysisIdInUrl, setResult]);

    const handleRestoreSetup = useCallback(() => {
        const meta = effectivePreviewMeta || previewMeta;
        const resolved = resolveCatalogSetup(
            meta?.company || result?.company || result?.target_company || "",
            meta?.role || result?.role || result?.target_role || "",
            result?.job_skills,
            companyRoles,
            jobDescriptions
        );

        // Always update company (clears stale company when missing from catalog).
        // Intentionally does NOT select or upload any previously analyzed PDF.
        setCompany(resolved.company);
        setRole(resolved.role);
        setRequiredSkills(resolved.requiredSkills);
        setJobDescription(resolved.jobDescription);

        if (resolved.warning) {
            toast.warning(resolved.warning);
        } else {
            toast.success("Analysis setup restored. Upload a PDF to run a new analysis.");
        }
    }, [
        effectivePreviewMeta,
        previewMeta,
        result,
        setCompany,
        setRole,
        setRequiredSkills,
        setJobDescription,
        toast,
    ]);

    const handleResetSetup = useCallback(() => {
        // Cancel pending fetches, clear setup form, exit preview, clear active result, and strip URL param.
        requestGuardRef.current.cancel();
        setCompany("");
        setRole("");
        setRequiredSkills([]);
        setJobDescription("");
        setIncludeEvidence(false);
        setFile(null);
        if (fileInputRef.current) {
            fileInputRef.current.value = "";
        }
        setResult(null);
        setIsHistoryPreview(false);
        setPreviewMeta(null);
        setAnalysisIdInUrl(null);
        toast.info("Analysis setup and active result cleared.");
    }, [
        setAnalysisIdInUrl,
        setCompany,
        setRole,
        setRequiredSkills,
        setJobDescription,
        setIncludeEvidence,
        setFile,
        setResult,
        toast,
    ]);

    // URL-based persistence: reacts ONLY to URL `analysisId` changes (never to result/isHistoryPreview toggles).
    useEffect(() => {
        const evaluation = evaluateUrlAnalysisLoad(
            analysisIdQuery,
            lastHandledUrlIdRef.current
        );

        if (evaluation.action === "clear") {
            lastHandledUrlIdRef.current = null;
            return;
        }
        if (evaluation.action === "invalid") {
            lastHandledUrlIdRef.current = null;
            toast.error("Invalid analysis link.");
            setAnalysisIdInUrl(null);
            return;
        }
        if (evaluation.action === "skip") {
            return;
        }

        const parsedId = evaluation.parsedId;
        const { seq, signal } = requestGuardRef.current.begin();

        async function loadAnalysisFromUrl() {
            try {
                const response = await apiFetch(
                    `/history/result/${encodePathSegment(parsedId)}`,
                    { signal }
                );
                if (!requestGuardRef.current.isCurrent(seq, signal)) return;
                const data = await response.json().catch(() => ({}));
                if (!requestGuardRef.current.isCurrent(seq, signal)) return;

                if (!response.ok) {
                    const message =
                        response.status === 403 || response.status === 404
                            ? "This analysis record is unavailable or you do not have access."
                            : data?.detail || "Unable to load saved analysis.";
                    toast.error(message);
                    lastHandledUrlIdRef.current = null;
                    setAnalysisIdInUrl(null);
                    return;
                }

                lastHandledUrlIdRef.current = parsedId;
                setResult(data);
                setIsHistoryPreview(true);
                setPreviewMeta(
                    resolveAuthoritativePreviewMeta({
                        historyId: parsedId,
                        resultData: data,
                    })
                );
            } catch (error) {
                if (error?.name === "AbortError" || !requestGuardRef.current.isCurrent(seq, signal)) {
                    return;
                }
                toast.error("Unable to load saved analysis.");
                lastHandledUrlIdRef.current = null;
                setAnalysisIdInUrl(null);
            }
        }

        loadAnalysisFromUrl();
    }, [analysisIdQuery, setAnalysisIdInUrl, setResult, toast]);

    useEffect(() => {
        if (!result) return;

        const timer = setTimeout(() => {
            setShowResults(true);
        }, 80);

        return () => {
            clearTimeout(timer);
            setShowResults(false);
        };
    }, [result]);

  const handleLogout = async () => {
      await logout();
      toast.info("You have been logged out.");
      navigate("/login", { replace: true });
  };

    useEffect(() => {

        async function loadDashboard() {

            await fetchHistory();

            await fetchDashboardStats();

            await fetchNotifications();

        }

        loadDashboard();

    }, [fetchNotifications]);

    useEffect(() => {
        return subscribeNotificationsUpdated(() => {
            fetchNotifications({ reset: true, offset: 0 });
        });
    }, [fetchNotifications]);

    useEffect(() => {
        const handleEsc = (e) => {
            if (e.key === "Escape" && isHistoryPreview) {
                if (clearAllConfirmOpen || showNotifications) {
                    return;
                }
                handleClosePreview();
            }
        };

        window.addEventListener("keydown", handleEsc);

        return () => {
            window.removeEventListener("keydown", handleEsc);
        };
    }, [isHistoryPreview, clearAllConfirmOpen, showNotifications, handleClosePreview]);

return (
<div className="container">

    <div className="dashboard-header">

        <div className="header-left">
            <h1>🎯 Resume Fit Analyzer</h1>
            <p>Optimize your resume for your target company and role.</p>
        </div>

        <div className="header-right">
            <div className="header-actions">

                <button
                    ref={notificationBtnRef}
                    type="button"
                    className="icon-btn notification-btn"
                    onClick={() => {
                        setShowProfileMenu(false);
                        setShowNotifications((prev) => {
                            const next = !prev;
                            if (next) {
                                // Refresh latest notifications without auto-marking them read.
                                fetchNotifications({ reset: true, offset: 0 });
                            }
                            return next;
                        });
                    }}
                    title="Notifications"
                    aria-label={
                        unreadCount > 0
                            ? `Notifications, ${unreadCount} unread`
                            : "Notifications"
                    }
                    aria-expanded={showNotifications}
                >
                    <svg
                        className="header-icon"
                        width="18"
                        height="18"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        aria-hidden="true"
                    >
                        <path d="M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9" />
                        <path d="M13.73 21a2 2 0 0 1-3.46 0" />
                    </svg>

                    {unreadCount > 0 && (
                        <span className="notification-badge">
                            {unreadCount > 99 ? "99+" : unreadCount}
                        </span>
                    )}
                </button>

                <div ref={notificationRef}>
                    <NotificationPopup
                        showNotifications={showNotifications}
                        notifications={notifications}
                        unreadCount={unreadCount}
                        totalCount={totalNotificationsCount}
                        hasMore={hasMoreNotifications}
                        loading={notificationsLoading}
                        loadingMore={notificationsLoadingMore}
                        error={notificationsError}
                        busyAll={notificationsBusyAll}
                        busyIds={busyNotificationIds}
                        onNotificationClick={handleNotificationClick}
                        onMarkOneRead={handleMarkNotificationRead}
                        onMarkAllRead={handleMarkAllNotificationsRead}
                        onDeleteOne={handleDeleteNotification}
                        onClearAllRequest={() => setClearAllConfirmOpen(true)}
                        onLoadMore={handleLoadMoreNotifications}
                        onRetry={() => fetchNotifications({ reset: true, offset: 0 })}
                    />
                </div>

                <button
                    type="button"
                    className="icon-btn theme-toggle-btn"
                    onClick={toggleTheme}
                    title={isDark ? "Switch to Light Theme" : "Switch to Dark Theme"}
                    aria-label={isDark ? "Switch to Light Theme" : "Switch to Dark Theme"}
                >
                    {isDark ? (
                        <svg
                            className="header-icon"
                            width="18"
                            height="18"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <circle cx="12" cy="12" r="5" />
                            <line x1="12" y1="1" x2="12" y2="3" />
                            <line x1="12" y1="21" x2="12" y2="23" />
                            <line x1="4.22" y1="4.22" x2="5.64" y2="5.64" />
                            <line x1="18.36" y1="18.36" x2="19.78" y2="19.78" />
                            <line x1="1" y1="12" x2="3" y2="12" />
                            <line x1="21" y1="12" x2="23" y2="12" />
                            <line x1="4.22" y1="19.78" x2="5.64" y2="18.36" />
                            <line x1="18.36" y1="5.64" x2="19.78" y2="4.22" />
                        </svg>
                    ) : (
                        <svg
                            className="header-icon"
                            width="18"
                            height="18"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <path d="M21 12.79A9 9 0 1 1 11.21 3 7 7 0 0 0 21 12.79z" />
                        </svg>
                    )}
                </button>

                <button
                    ref={profileBtnRef}
                    type="button"
                    className="profile-circle"
                    onClick={() => {
                        setShowNotifications(false);
                        setShowProfileMenu((prev) => !prev);
                    }}
                    title="User Profile"
                    aria-label="User Profile"
                    aria-expanded={showProfileMenu}
                >
                    {(user?.name || "U").charAt(0).toUpperCase()}
                </button>

                <div ref={profileMenuRef}>
                    <ProfileMenu
                        showProfileMenu={showProfileMenu}
                        handleLogout={handleLogout}
                        result={result}
                        isHistoryPreview={isHistoryPreview}
                        previewMeta={effectivePreviewMeta}
                        analysisId={effectivePreviewMeta?.historyId ?? null}
                        company={company}
                        role={role}
                        requiredSkills={requiredSkills}
                        file={file}
                    />
                </div>

            </div>
        </div>
    </div>

    <StatsCards stats={stats} />

    <DashboardBody
        showResults={showResults}

        loading={loading}
        loadingStep={loadingStep}
        result={result}

        isHistoryPreview={isHistoryPreview}
        previewMeta={effectivePreviewMeta}
        onRestoreSetup={handleRestoreSetup}
        onClosePreview={handleClosePreview}
        onResetSetup={handleResetSetup}

        company={company}
        setCompany={setCompany}

        role={role}
        setRole={setRole}

        requiredSkills={requiredSkills}
        setRequiredSkills={setRequiredSkills}

        setJobDescription={setJobDescription}

        includeEvidence={includeEvidence}
        setIncludeEvidence={setIncludeEvidence}

        file={file}
        setFile={setFile}
        fileInputRef={fileInputRef}

        analyzeResume={analyzeResume}
        successMessage={successMessage}

        jobDescriptions={jobDescriptions}
        companyRoles={companyRoles}
    />

{(result || history.length > 0) && (

    <div className="analytics-section">

        <div className="analytics-container">

            <h2 className="analytics-heading">
                📊 Resume Analytics Dashboard
            </h2>

            <div className="analytics-grid">

                <CompanyChart
                    history={history}
                    companyStats={analytics?.companyStats || null}
                />

                <RoleChart
                    history={history}
                    roleStats={analytics?.roleStats || null}
                />

            </div>

            <div className="analytics-full">

                <ATSChart
                    history={history}
                />

            </div>

            {analytics?.skillAnalyticsCoverage?.totalRecords > 0 && (
                <div className="card analytics-card">
                    <div className="analytics-card-header">
                        <h2>🧩 Most Frequently Missing Skills</h2>
                        <p className="analytics-coverage-note">
                            Based on {analytics.skillAnalyticsCoverage.recordsWithSkillData} of {analytics.skillAnalyticsCoverage.totalRecords} analyses
                        </p>
                    </div>
                    {Array.isArray(analytics.topMissingSkills) && analytics.topMissingSkills.length > 0 ? (
                        <div className="missing-skills-list">
                            {analytics.topMissingSkills.map((item) => (
                                <div key={item.skill} className="missing-skill-row">
                                    <div className="missing-skill-meta">
                                        <span>{item.skill}</span>
                                        <span>{item.count}× ({Number(item.percentage).toFixed(1)}%)</span>
                                    </div>
                                    <div className="missing-skill-bar-track">
                                        <div
                                            className="missing-skill-bar-fill"
                                            style={{ width: `${Math.min(100, Math.max(0, Number(item.percentage) || 0))}%` }}
                                        />
                                    </div>
                                </div>
                            ))}
                        </div>
                    ) : (
                        <div className="analytics-empty">
                            <p>No missing skills recorded across analyses with skill data.</p>
                        </div>
                    )}
                </div>
            )}

        </div>

    </div>

)}

<Footer
    result={result}
    isHistoryPreview={isHistoryPreview}
    previewMeta={effectivePreviewMeta}
    analysisId={effectivePreviewMeta?.historyId ?? null}
    company={company}
    role={role}
    requiredSkills={requiredSkills}
    file={file}
/>

<ConfirmModal
    open={clearAllConfirmOpen}
    title="Clear all notifications?"
    message="This will permanently remove all notifications from your account. Your resume analysis history will not be affected."
    confirmLabel={notificationsBusyAll ? "Clearing..." : "Clear all"}
    cancelLabel="Cancel"
    destructive
    onConfirm={handleClearAllNotifications}
    onCancel={() => {
        if (!notificationsBusyAll) {
            setClearAllConfirmOpen(false);
        }
    }}
/>

</div>
        
);
}

export default Dashboard;