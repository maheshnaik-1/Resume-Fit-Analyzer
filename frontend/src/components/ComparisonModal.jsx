import { useEffect, useRef } from "react";
import "../styles/comparison.css";
import { formatHistoryDate } from "../utils/historyUtils";

function SkillPills({ items, variantClass, emptyText }) {
    if (!items || items.length === 0) {
        return <p className="comparison-empty-note">{emptyText}</p>;
    }
    return (
        <div className="comparison-pill-list">
            {items.map((skill) => (
                <span key={skill} className={`comparison-pill ${variantClass}`}>
                    {skill}
                </span>
            ))}
        </div>
    );
}

function ComparisonModal({ open, loading, error, data, onClose }) {
    const closeBtnRef = useRef(null);

    useEffect(() => {
        if (!open) return undefined;
        closeBtnRef.current?.focus();

        const handleKeyDown = (event) => {
            if (event.key === "Escape") {
                event.stopPropagation();
                onClose();
            }
        };
        window.addEventListener("keydown", handleKeyDown);
        return () => window.removeEventListener("keydown", handleKeyDown);
    }, [open, onClose]);

    if (!open) return null;

    const delta = data?.scoreDelta ?? 0;
    const deltaSign = delta > 0 ? "+" : "";
    const deltaClass =
        data?.trend === "higher"
            ? "comparison-delta-higher"
            : data?.trend === "lower"
            ? "comparison-delta-lower"
            : "comparison-delta-unchanged";

    return (
        <div className="comparison-backdrop" onClick={onClose} role="presentation">
            <div
                className="comparison-dialog"
                role="dialog"
                aria-modal="true"
                aria-labelledby="comparison-modal-title"
                onClick={(e) => e.stopPropagation()}
            >
                <div className="comparison-header">
                    <div>
                        <h2 id="comparison-modal-title">Analysis Comparison</h2>
                        <p>Ordered chronologically (earlier analysis on the left, later analysis on the right).</p>
                    </div>
                    <button
                        ref={closeBtnRef}
                        type="button"
                        className="comparison-close-btn"
                        onClick={onClose}
                        aria-label="Close comparison"
                    >
                        Close
                    </button>
                </div>

                {loading ? (
                    <p className="comparison-empty-note" role="status" aria-live="polite">
                        Loading comparison...
                    </p>
                ) : error ? (
                    <div className="comparison-warning-item" role="alert">
                        {error}
                    </div>
                ) : data ? (
                    <>
                        {Array.isArray(data.warnings) && data.warnings.length > 0 && (
                            <div className="comparison-warnings" role="note">
                                {data.warnings.map((w, idx) => (
                                    <div key={idx} className="comparison-warning-item">
                                        {w}
                                    </div>
                                ))}
                            </div>
                        )}

                        <div className="comparison-score-banner">
                            <span className={`comparison-delta-badge ${deltaClass}`}>
                                {deltaSign}{Number(delta).toFixed(2)}%
                            </span>
                            <div className="comparison-delta-summary">
                                {data.scoreDifferenceSummary}
                            </div>
                        </div>

                        <div className="comparison-side-grid">
                            <div className="comparison-side-card">
                                <div className="comparison-side-label">Earlier Analysis</div>
                                <div className="comparison-side-company">{data.base.company}</div>
                                <div className="comparison-side-role">{data.base.role}</div>
                                <div className="comparison-side-score">{Number(data.base.atsScore).toFixed(2)}%</div>
                                <div className="comparison-side-meta">
                                    {formatHistoryDate(data.base.analyzedAt)}
                                    {data.base.filename ? ` • ${data.base.filename}` : ""}
                                </div>
                            </div>

                            <div className="comparison-side-card">
                                <div className="comparison-side-label">Later Analysis</div>
                                <div className="comparison-side-company">{data.target.company}</div>
                                <div className="comparison-side-role">{data.target.role}</div>
                                <div className="comparison-side-score">{Number(data.target.atsScore).toFixed(2)}%</div>
                                <div className="comparison-side-meta">
                                    {formatHistoryDate(data.target.analyzedAt)}
                                    {data.target.filename ? ` • ${data.target.filename}` : ""}
                                </div>
                            </div>
                        </div>

                        <div className="comparison-diff-grid">
                            <div className="comparison-diff-box">
                                <h3>Matched Skills Gained ({data.matchedSkillsGained.length})</h3>
                                <SkillPills
                                    items={data.matchedSkillsGained}
                                    variantClass="comparison-pill-gained"
                                    emptyText="No additional matched skills recorded."
                                />
                            </div>
                            <div className="comparison-diff-box">
                                <h3>Matched Skills No Longer Present ({data.matchedSkillsLost.length})</h3>
                                <SkillPills
                                    items={data.matchedSkillsLost}
                                    variantClass="comparison-pill-lost"
                                    emptyText="No previously matched skills dropped."
                                />
                            </div>
                            <div className="comparison-diff-box">
                                <h3>Missing in Later Analysis ({data.stillMissing.length})</h3>
                                <SkillPills
                                    items={data.stillMissing}
                                    variantClass="comparison-pill-missing"
                                    emptyText="No missing required skills in the later analysis."
                                />
                            </div>
                            <div className="comparison-diff-box">
                                <h3>Matched in Both ({data.matchedInBoth.length})</h3>
                                <SkillPills
                                    items={data.matchedInBoth}
                                    variantClass=""
                                    emptyText="No overlapping matched skills."
                                />
                            </div>
                        </div>
                    </>
                ) : null}
            </div>
        </div>
    );
}

export default ComparisonModal;
