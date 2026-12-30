import { sanitizeRequirementAnalysis } from "../utils/requirementAnalysis";

const CATEGORY_SECTIONS = [
    { key: "experience", title: "💼 Experience" },
    { key: "education", title: "🎓 Education" },
    { key: "certifications", title: "📜 Certifications" },
];

/**
 * Displays non-skill job requirement comparisons (experience, education, certifications).
 * Renders a safe empty state for historical records or JDs without non-skill requirements.
 */
function JobRequirementsPanel({ requirementAnalysis }) {
    const data = sanitizeRequirementAnalysis(requirementAnalysis);

    return (
        <section
            className="job-requirements-section"
            aria-label="Job requirements analysis"
        >
            <div className="job-requirements-header">
                <div className="job-requirements-heading">
                    <h2>📋 Job Requirements Analysis</h2>
                    <p>
                        {data.total > 0
                            ? `${data.counts.satisfied} satisfied · ${data.counts.missing} missing · ${data.counts.insufficient} insufficient evidence (informational only — does not affect ATS score)`
                            : "Experience, education, and certification requirement checks (does not affect ATS score)"}
                    </p>
                </div>
            </div>

            {data.total === 0 ? (
                <div className="empty-state">
                    No additional experience, education, or certification requirements detected for this analysis.
                </div>
            ) : (
                <div className="job-requirements-groups">
                    {CATEGORY_SECTIONS.map(({ key, title }) => {
                        const items = data[key];
                        if (!items || items.length === 0) {
                            return null;
                        }
                        return (
                            <div key={key} className="job-requirements-group">
                                <h3 className="job-requirements-group-title">
                                    {title} ({items.length})
                                </h3>
                                <div className="job-requirements-list">
                                    {items.map((item, idx) => (
                                        <div
                                            key={`${item.category}-${item.requirementLabel}-${item.level}-${idx}`}
                                            className={`job-requirement-row status-${item.statusTone}`}
                                        >
                                            <div className="job-requirement-row-top">
                                                <span className="job-requirement-label">
                                                    {item.requirementLabel}
                                                </span>
                                                <div className="job-requirement-badges">
                                                    <span
                                                        className={`job-requirement-level level-${item.levelTone}`}
                                                    >
                                                        {item.levelLabel}
                                                    </span>
                                                    <span
                                                        className={`job-requirement-status tone-${item.statusTone}`}
                                                    >
                                                        {item.statusLabel}
                                                    </span>
                                                </div>
                                            </div>
                                            {item.explanation && (
                                                <p className="job-requirement-explanation">
                                                    {item.explanation}
                                                </p>
                                            )}
                                            {item.evidenceReferences.length > 0 && (
                                                <div className="job-requirement-evidence">
                                                    <span className="job-requirement-evidence-label">
                                                        Evidence:
                                                    </span>
                                                    {item.evidenceReferences.map((ref, refIdx) => (
                                                        <span
                                                            key={`${ref}-${refIdx}`}
                                                            className="job-requirement-evidence-chip"
                                                        >
                                                            {ref}
                                                        </span>
                                                    ))}
                                                </div>
                                            )}
                                        </div>
                                    ))}
                                </div>
                            </div>
                        );
                    })}
                </div>
            )}
        </section>
    );
}

export default JobRequirementsPanel;
