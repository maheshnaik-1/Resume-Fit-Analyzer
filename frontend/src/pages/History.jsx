import { useState, useEffect } from "react";
import { useNavigate, useLocation } from "react-router-dom";
import jsPDF from "jspdf";
import autoTable from "jspdf-autotable";
import { apiFetch, encodePathSegment } from "../utils/api";
import {
    clampPage,
    countDistinctNormalized,
    escapeCsvCell,
    formatHistoryDate,
    parseHistoryDate,
    toggleComparisonSelection,
} from "../utils/historyUtils";
import {
    broadcastNotificationsUpdated,
    buildPreviewMeta,
} from "../utils/notificationUtils";
import { buildDashboardReturnUrl } from "../utils/previewState";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import ConfirmModal from "../components/ConfirmModal";
import ComparisonModal from "../components/ComparisonModal";

function History(){

    const [history, setHistory] = useState([]);
    const [loading, setLoading] = useState(true);
    const [loadError, setLoadError] = useState("");
    const [search, setSearch] = useState("");
    const [sortBy, setSortBy] = useState("newest");
    const [currentPage, setCurrentPage] = useState(1);
    const [pendingDeleteId, setPendingDeleteId] = useState(null);
    const [selectedIds, setSelectedIds] = useState([]);
    const [compareOpen, setCompareOpen] = useState(false);
    const [compareLoading, setCompareLoading] = useState(false);
    const [compareError, setCompareError] = useState("");
    const [compareData, setCompareData] = useState(null);
    const rowsPerPage = 10;
    const navigate = useNavigate();
    const location = useLocation();
    const { user } = useAuth();
    const { toast } = useToast();

    const fetchHistory = async () => {
        setLoading(true);
        setLoadError("");
        try {
            const response = await apiFetch("/history");

            if (!response.ok) {
                const errData = await response.json().catch(() => ({}));
                const msg = errData.detail || "Unable to load analysis history.";
                setLoadError(msg);
                toast.error(msg);
                return;
            }

            const data = await response.json();

            if (Array.isArray(data)) {
                setHistory(data);
                setSelectedIds((prev) => prev.filter((id) => data.some((item) => item.id === id)));
            }
        } catch (error) {
            console.log(error);
            const msg = "Backend connection failed. Unable to load history.";
            setLoadError(msg);
            toast.error(msg);
        } finally {
            setLoading(false);
        }
    };

    useEffect(() => {
        let isMounted = true;

        async function loadHistory() {
            setLoading(true);
            setLoadError("");
            try {
                const response = await apiFetch("/history");

                if (!response.ok) {
                    const errData = await response.json().catch(() => ({}));
                    if (isMounted) {
                        setLoadError(errData.detail || "Unable to load analysis history.");
                    }
                    return;
                }

                const data = await response.json();

                if (isMounted && Array.isArray(data)) {
                    setHistory(data);
                }
            } catch (error) {
                console.log(error);
                if (isMounted) {
                    setLoadError("Backend connection failed. Unable to load history.");
                }
            } finally {
                if (isMounted) {
                    setLoading(false);
                }
            }
        }

        loadHistory();

        return () => {
            isMounted = false;
        };
    }, []);

    const filteredHistory = history.filter((item) => {
        const query = search.trim().toLowerCase();
        const company = (item.company || "").toLowerCase();
        const role = (item.role || "").toLowerCase();

        return company.includes(query) || role.includes(query);
    });

    const sortedHistory = [...filteredHistory].sort((a, b) => {
        if (sortBy === "highest") {
            return (b.ats_score ?? 0) - (a.ats_score ?? 0);
        }

        if (sortBy === "lowest") {
            return (a.ats_score ?? 0) - (b.ats_score ?? 0);
        }

        const timeA = parseHistoryDate(a.analyzed_at)?.getTime() ?? 0;
        const timeB = parseHistoryDate(b.analyzed_at)?.getTime() ?? 0;

        if (sortBy === "oldest") {
            return timeA - timeB;
        }

        return timeB - timeA;
    });

    const totalPages = Math.ceil(sortedHistory.length / rowsPerPage);
    const safeCurrentPage = clampPage(currentPage, totalPages);
    const startIndex = (safeCurrentPage - 1) * rowsPerPage;

    const currentRows = sortedHistory.slice(
        startIndex,
        startIndex + rowsPerPage
    );

    const totalAnalyses = history.length;

    const highestATS =
        history.length > 0
            ? Math.max(...history.map((item) => Number(item.ats_score) || 0)).toFixed(2)
            : 0;

    const totalCompanies = countDistinctNormalized(history, "company");
    const totalRoles = countDistinctNormalized(history, "role");

    const exportCSV = () => {
        if (history.length === 0) {
            toast.warning("No history available.");
            return;
        }

        const headers = ["Company", "Role", "ATS Score", "Date"];

        const rows = history.map((item) => [
            escapeCsvCell(item.company),
            escapeCsvCell(item.role),
            escapeCsvCell(Number(item.ats_score ?? 0)),
            escapeCsvCell(item.analyzed_at),
        ]);

        const csvContent = [
            headers.map(escapeCsvCell).join(","),
            ...rows.map((row) => row.join(",")),
        ].join("\r\n");

        const blob = new Blob(
            [csvContent],
            { type: "text/csv;charset=utf-8;" }
        );

        const url = URL.createObjectURL(blob);
        const link = document.createElement("a");
        link.href = url;
        const today = new Date().toISOString().split("T")[0];
        link.download = `Resume_History_${today}.csv`;
        link.click();
        URL.revokeObjectURL(url);
    };

    const exportPDF = () => {

        if (history.length === 0) {

            toast.warning("No history available.");

            return;

        }

        const doc = new jsPDF();

        doc.setFontSize(20);

        doc.text("Resume Fit Analyzer", 14, 18);

        doc.setFontSize(14);

        doc.text("Resume Analysis History", 14, 30);

        doc.setFontSize(11);

        doc.text(
            `User: ${user?.email || ""}`,
            14,
            40
        );

        doc.text(
            `Export Date: ${new Date().toLocaleDateString()}`,
            14,
            48
        );

        autoTable(doc, {

            startY: 58,

            head: [[
                "Company",
                "Role",
                "ATS Score",
                "Date"
            ]],

            body: history.map(item => [

                item.company,

                item.role,

                `${item.ats_score}%`,

                formatHistoryDate(item.analyzed_at)

            ])

        });

        const today = new Date().toISOString().split("T")[0];

        doc.save(`Resume_History_${today}.pdf`);

    };

    const openHistoryResult = async (historyId) => {
        try {

            const response = await apiFetch(
                `/history/result/${encodePathSegment(historyId)}`
            );

            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                toast.error(data.detail || "Unable to open saved analysis.");
                return;
            }

            const row = history.find((item) => item.id === historyId) || null;
            navigate(`/dashboard?analysisId=${encodePathSegment(historyId)}`, {
                state: {
                    analysisResult: data,
                    previewMeta: buildPreviewMeta(historyId, data, row),
                }
            });

        } catch (error) {
            console.log(error);
            toast.error("Unable to open saved analysis.");
        }
    };

    const deleteHistory = (historyId) => {
        setPendingDeleteId(historyId);
    };

    const handleToggleSelect = (historyId) => {
        setSelectedIds((prev) => {
            if (!prev.includes(historyId) && prev.length >= 2) {
                toast.info("You can compare up to 2 analyses at a time. Uncheck one first.");
                return prev;
            }
            return toggleComparisonSelection(prev, historyId, 2);
        });
    };

    const handleCompareSelected = async () => {
        if (selectedIds.length !== 2) return;
        const [baseId, targetId] = selectedIds;
        setCompareOpen(true);
        setCompareLoading(true);
        setCompareError("");
        setCompareData(null);
        try {
            const response = await apiFetch(
                `/history/compare?baseId=${encodePathSegment(baseId)}&targetId=${encodePathSegment(targetId)}`
            );
            const data = await response.json().catch(() => ({}));
            if (!response.ok) {
                setCompareError(data.detail || "Unable to compare the selected analyses.");
                return;
            }
            setCompareData(data);
        } catch (err) {
            console.log(err);
            setCompareError("Backend connection failed. Unable to compare analyses.");
        } finally {
            setCompareLoading(false);
        }
    };

    const confirmDeleteHistory = async () => {
        const historyId = pendingDeleteId;
        setPendingDeleteId(null);
        if (historyId == null) return;

        try {
            const response = await apiFetch(
                `/history/${encodePathSegment(historyId)}`,
                {
                    method: "DELETE",
                }
            );

            if (!response.ok) {
                const errData = await response.json().catch(() => ({}));
                toast.error(errData.detail || "Unable to delete analysis.");
                return;
            }

            toast.success("Analysis deleted.");
            broadcastNotificationsUpdated();
            fetchHistory();
        } catch (error) {
            console.log(error);
            toast.error("Unable to delete analysis.");
        }
    };

    return (

        <div className="history-container">

        <div className="history-header-block">

            <button
                type="button"
                className="history-back-btn"
                onClick={() =>
                    navigate(buildDashboardReturnUrl(location.state), {
                        state: location.state,
                    })
                }
                aria-label="Back to Results"
            >
                <svg
                    className="history-back-icon"
                    width="16"
                    height="16"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                >
                    <line x1="19" y1="12" x2="5" y2="12"></line>
                    <polyline points="12 19 5 12 12 5"></polyline>
                </svg>
                <span>Back to Results</span>
            </button>

            <div className="history-title-group">
                <h1 className="history-title">Analysis History</h1>
                <p className="history-subtitle">
                    View, search and manage all your previous resume analyses.
                </p>
            </div>

        </div>

        <div className="history-summary-ribbon">

            <div className="history-stat-card">
                <div className="history-stat-icon">
                    <svg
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
                        <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                        <polyline points="14 2 14 8 20 8" />
                        <line x1="16" y1="13" x2="8" y2="13" />
                        <line x1="16" y1="17" x2="8" y2="17" />
                        <polyline points="10 9 9 9 8 9" />
                    </svg>
                </div>
                <div className="history-stat-info">
                    <span className="history-stat-label">Total Analyses</span>
                    <span className="history-stat-value">{totalAnalyses}</span>
                </div>
            </div>

            <div className="history-stat-card">
                <div className="history-stat-icon">
                    <svg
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
                        <circle cx="12" cy="8" r="7" />
                        <polyline points="8.21 13.89 7 23 12 20 17 23 15.79 13.88" />
                    </svg>
                </div>
                <div className="history-stat-info">
                    <span className="history-stat-label">Highest ATS Score</span>
                    <span className="history-stat-value">{highestATS}%</span>
                </div>
            </div>

            <div className="history-stat-card">
                <div className="history-stat-icon">
                    <svg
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
                        <rect x="4" y="2" width="16" height="20" rx="2" ry="2" />
                        <line x1="9" y1="22" x2="9" y2="22.01" />
                        <line x1="15" y1="22" x2="15" y2="22.01" />
                        <line x1="8" y1="6" x2="16" y2="6" />
                        <line x1="8" y1="10" x2="16" y2="10" />
                        <line x1="8" y1="14" x2="16" y2="14" />
                        <line x1="8" y1="18" x2="16" y2="18" />
                    </svg>
                </div>
                <div className="history-stat-info">
                    <span className="history-stat-label">Target Companies</span>
                    <span className="history-stat-value">{totalCompanies}</span>
                </div>
            </div>

            <div className="history-stat-card">
                <div className="history-stat-icon">
                    <svg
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
                        <rect x="2" y="7" width="20" height="14" rx="2" ry="2" />
                        <path d="M16 21V5a2 2 0 0 0-2-2h-4a2 2 0 0 0-2 2v16" />
                    </svg>
                </div>
                <div className="history-stat-info">
                    <span className="history-stat-label">Target Roles</span>
                    <span className="history-stat-value">{totalRoles}</span>
                </div>
            </div>

        </div>

        <div className="history-toolbar-card">

            <div className="history-search-wrapper">
                <svg
                    className="history-search-icon"
                    width="16"
                    height="16"
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                    aria-hidden="true"
                >
                    <circle cx="11" cy="11" r="8" />
                    <line x1="21" y1="21" x2="16.65" y2="16.65" />
                </svg>
                <input
                    type="text"
                    placeholder="Search by company or role..."
                    value={search}
                    onChange={(e) => {
                        setSearch(e.target.value);
                        setCurrentPage(1);
                    }}
                    className="history-search-input"
                    aria-label="Search by company or role"
                />
                {search && (
                    <button
                        type="button"
                        className="history-search-clear"
                        onClick={() => {
                            setSearch("");
                            setCurrentPage(1);
                        }}
                        title="Clear search"
                        aria-label="Clear search"
                    >
                        <svg
                            width="14"
                            height="14"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <line x1="18" y1="6" x2="6" y2="18" />
                            <line x1="6" y1="6" x2="18" y2="18" />
                        </svg>
                    </button>
                )}
            </div>

            <div className="history-sort-wrapper">
                <select
                    value={sortBy}
                    onChange={(e) => {
                        setSortBy(e.target.value);
                        setCurrentPage(1);
                    }}
                    className="history-sort-select"
                    aria-label="Sort history by"
                >
                    <option value="newest">Newest First</option>
                    <option value="oldest">Oldest First</option>
                    <option value="highest">Highest ATS</option>
                    <option value="lowest">Lowest ATS</option>
                </select>
            </div>

            <div className="history-export-group">
                <button
                    type="button"
                    className="btn btn-secondary history-export-btn"
                    onClick={exportCSV}
                    title="Export history as CSV"
                >
                    <svg
                        width="15"
                        height="15"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        aria-hidden="true"
                    >
                        <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                        <polyline points="7 10 12 15 17 10" />
                        <line x1="12" y1="15" x2="12" y2="3" />
                    </svg>
                    <span>CSV</span>
                </button>

                <button
                    type="button"
                    className="btn btn-primary history-export-btn"
                    onClick={exportPDF}
                    title="Export history as PDF"
                >
                    <svg
                        width="15"
                        height="15"
                        viewBox="0 0 24 24"
                        fill="none"
                        stroke="currentColor"
                        strokeWidth="2"
                        strokeLinecap="round"
                        strokeLinejoin="round"
                        aria-hidden="true"
                    >
                        <path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4" />
                        <polyline points="7 10 12 15 17 10" />
                        <line x1="12" y1="15" x2="12" y2="3" />
                    </svg>
                    <span>PDF</span>
                </button>
            </div>

        </div>

        {selectedIds.length > 0 && (
            <div className="history-compare-bar" role="region" aria-label="Analysis comparison controls">
                <span>
                    {selectedIds.length === 2
                        ? "2 analyses selected and ready to compare."
                        : "Select 1 more analysis to compare side by side."}
                </span>
                <div className="history-compare-actions">
                    <button
                        type="button"
                        className="btn btn-secondary"
                        onClick={() => setSelectedIds([])}
                    >
                        Clear
                    </button>
                    <button
                        type="button"
                        className="btn btn-primary"
                        disabled={selectedIds.length !== 2}
                        onClick={handleCompareSelected}
                    >
                        Compare Selected ({selectedIds.length}/2)
                    </button>
                </div>
            </div>
        )}

        {loading ? (
            <div className="result-card history-card history-empty-card" role="status" aria-live="polite">
                <p className="history-empty-desc">Loading analysis history...</p>
            </div>
        ) : loadError ? (
            <div className="result-card history-card history-empty-card" role="alert">
                <p className="history-empty-desc">{loadError}</p>
                <button type="button" className="btn btn-primary" onClick={fetchHistory}>
                    Retry
                </button>
            </div>
        ) : history.length === 0 ? (

            <div className="result-card history-card history-empty-card">

                <div className="history-empty-container">

                    <div className="history-empty-icon-wrap">
                        <svg
                            className="history-empty-icon"
                            width="36"
                            height="36"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="1.8"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" />
                            <polyline points="14 2 14 8 20 8" />
                            <line x1="12" y1="18" x2="12" y2="12" />
                            <line x1="9" y1="15" x2="15" y2="15" />
                        </svg>
                    </div>

                    <h3 className="history-empty-title">No analyses yet</h3>

                    <p className="history-empty-desc">
                        Your analyzed resumes will appear here once you complete your first analysis.
                    </p>

                    <button
                        type="button"
                        className="btn btn-primary history-empty-action-btn"
                        onClick={() =>
                            navigate("/dashboard", {
                                state: location.state,
                            })
                        }
                    >
                        <svg
                            width="15"
                            height="15"
                            viewBox="0 0 24 24"
                            fill="none"
                            stroke="currentColor"
                            strokeWidth="2"
                            strokeLinecap="round"
                            strokeLinejoin="round"
                            aria-hidden="true"
                        >
                            <line x1="12" y1="5" x2="12" y2="19" />
                            <line x1="5" y1="12" x2="19" y2="12" />
                        </svg>
                        <span>Start New Analysis</span>
                    </button>

                </div>

            </div>

        ) : (

            <div className="result-card history-card">

            <div className="history-table-wrapper">

                <table className="history-table">

                <thead>

                    <tr>
                    <th className="history-col-select" aria-label="Select for comparison">Compare</th>
                    <th className="history-th-company">Company</th>
                    <th className="history-th-role">Role</th>
                    <th className="history-th-score">ATS Score</th>
                    <th className="history-th-date">Date</th>
                    <th className="history-th-action">Action</th>
                    </tr>

                </thead>

                <tbody>

                    {sortedHistory.length === 0 ? (

                    <tr className="history-empty-row">

                        <td colSpan="6">
                            <div className="history-search-zero-state">
                                <div className="history-search-zero-icon-wrap">
                                    <svg
                                        className="history-search-zero-icon"
                                        width="28"
                                        height="28"
                                        viewBox="0 0 24 24"
                                        fill="none"
                                        stroke="currentColor"
                                        strokeWidth="2"
                                        strokeLinecap="round"
                                        strokeLinejoin="round"
                                        aria-hidden="true"
                                    >
                                        <circle cx="11" cy="11" r="8" />
                                        <line x1="21" y1="21" x2="16.65" y2="16.65" />
                                        <line x1="8" y1="11" x2="14" y2="11" />
                                    </svg>
                                </div>
                                <h4 className="history-search-zero-title">No matching analyses</h4>
                                <p className="history-search-zero-desc">
                                    No results found{search ? ` for "${search}"` : ""}. Try a different company or role.
                                </p>
                                {search && (
                                    <button
                                        type="button"
                                        className="btn btn-secondary history-reset-search-btn"
                                        onClick={() => {
                                            setSearch("");
                                            setCurrentPage(1);
                                        }}
                                    >
                                        <svg
                                            width="14"
                                            height="14"
                                            viewBox="0 0 24 24"
                                            fill="none"
                                            stroke="currentColor"
                                            strokeWidth="2"
                                            strokeLinecap="round"
                                            strokeLinejoin="round"
                                            aria-hidden="true"
                                        >
                                            <line x1="18" y1="6" x2="6" y2="18" />
                                            <line x1="6" y1="6" x2="18" y2="18" />
                                        </svg>
                                        <span>Clear Search</span>
                                    </button>
                                )}
                            </div>
                        </td>

                    </tr>

                    ) : (

                    currentRows.map((item, index) => (

                        <tr
                            key={item.id || index}
                            className="history-row"
                            tabIndex={0}
                            onClick={() => openHistoryResult(item.id)}
                            onKeyDown={(e) => {
                                if (e.key === "Enter" || e.key === " ") {
                                    e.preventDefault();
                                    openHistoryResult(item.id);
                                }
                            }}
                            title="Click or press Enter to view detailed analysis"
                        >

                        <td
                            className="history-col-select"
                            onClick={(e) => e.stopPropagation()}
                            onKeyDown={(e) => e.stopPropagation()}
                        >
                            <input
                                type="checkbox"
                                checked={selectedIds.includes(item.id)}
                                onChange={() => handleToggleSelect(item.id)}
                                aria-label={`Select ${item.company} ${item.role} for comparison`}
                            />
                        </td>

                        <td className="history-col-company">
                            <span className="history-company-name">{item.company}</span>
                        </td>

                        <td className="history-col-role">
                            <span className="history-role-name">{item.role}</span>
                        </td>

                        <td className="history-col-score">

                            <span
                                className={`history-score-badge ${
                                    item.ats_score >= 80
                                        ? "history-score-high"
                                        : item.ats_score >= 60
                                        ? "history-score-mid"
                                        : "history-score-low"
                                }`}
                            >
                                {Number(item.ats_score).toFixed(2)}%
                            </span>

                        </td>

                        <td className="history-col-date">
                            <div className="history-date-wrapper">
                                <svg
                                    className="history-date-icon"
                                    width="13"
                                    height="13"
                                    viewBox="0 0 24 24"
                                    fill="none"
                                    stroke="currentColor"
                                    strokeWidth="2"
                                    strokeLinecap="round"
                                    strokeLinejoin="round"
                                    aria-hidden="true"
                                >
                                    <rect x="3" y="4" width="18" height="18" rx="2" ry="2" />
                                    <line x1="16" y1="2" x2="16" y2="6" />
                                    <line x1="8" y1="2" x2="8" y2="6" />
                                    <line x1="3" y1="10" x2="21" y2="10" />
                                </svg>
                                <span>{formatHistoryDate(item.analyzed_at)}</span>
                            </div>
                        </td>

                        <td className="history-col-action">

                            <button
                                type="button"
                                className="history-delete-btn"
                                onClick={(e) => {
                                    e.stopPropagation();
                                    deleteHistory(item.id);
                                }}
                                title="Delete analysis record"
                                aria-label={`Delete analysis for ${item.company} ${item.role}`}
                            >
                                <svg
                                    className="history-delete-icon"
                                    width="13"
                                    height="13"
                                    viewBox="0 0 24 24"
                                    fill="none"
                                    stroke="currentColor"
                                    strokeWidth="2"
                                    strokeLinecap="round"
                                    strokeLinejoin="round"
                                    aria-hidden="true"
                                >
                                    <polyline points="3 6 5 6 21 6" />
                                    <path d="M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6m3 0V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2" />
                                    <line x1="10" y1="11" x2="10" y2="17" />
                                    <line x1="14" y1="11" x2="14" y2="17" />
                                </svg>
                                <span>Delete</span>
                            </button>

                        </td>

                        </tr>

                    ))

                    )}

                </tbody>

                </table>

            </div>

            {totalPages > 0 && sortedHistory.length > 0 && (

                <div className="history-pagination-wrapper">

                    <div className="pagination">

                        <button
                            type="button"
                            className="pagination-btn pagination-prev-btn"
                            disabled={currentPage === 1}
                            onClick={() => setCurrentPage(currentPage - 1)}
                            aria-label="Previous Page"
                        >
                            <svg
                                width="14"
                                height="14"
                                viewBox="0 0 24 24"
                                fill="none"
                                stroke="currentColor"
                                strokeWidth="2"
                                strokeLinecap="round"
                                strokeLinejoin="round"
                                aria-hidden="true"
                            >
                                <line x1="19" y1="12" x2="5" y2="12" />
                                <polyline points="12 19 5 12 12 5" />
                            </svg>
                            <span className="pagination-btn-text">Previous</span>
                        </button>

                        <div className="pagination-info">
                            <span>Page</span>
                            <span className="pagination-current-page">{currentPage}</span>
                            <span>of</span>
                            <span className="pagination-total-pages">{totalPages || 1}</span>
                        </div>

                        <button
                            type="button"
                            className="pagination-btn pagination-next-btn"
                            disabled={currentPage === totalPages || totalPages === 0}
                            onClick={() => setCurrentPage(currentPage + 1)}
                            aria-label="Next Page"
                        >
                            <span className="pagination-btn-text">Next</span>
                            <svg
                                width="14"
                                height="14"
                                viewBox="0 0 24 24"
                                fill="none"
                                stroke="currentColor"
                                strokeWidth="2"
                                strokeLinecap="round"
                                strokeLinejoin="round"
                                aria-hidden="true"
                            >
                                <line x1="5" y1="12" x2="19" y2="12" />
                                <polyline points="12 5 19 12 12 19" />
                            </svg>
                        </button>

                    </div>

                </div>

            )}

            </div>

        )}

        <ConfirmModal
            open={pendingDeleteId !== null}
            title="Delete Analysis"
            message="Are you sure you want to delete this analysis? This action cannot be undone."
            confirmLabel="Delete"
            cancelLabel="Cancel"
            destructive={true}
            onConfirm={confirmDeleteHistory}
            onCancel={() => setPendingDeleteId(null)}
        />

        <ComparisonModal
            open={compareOpen}
            loading={compareLoading}
            error={compareError}
            data={compareData}
            onClose={() => setCompareOpen(false)}
        />

        </div>

    );

}

export default History;