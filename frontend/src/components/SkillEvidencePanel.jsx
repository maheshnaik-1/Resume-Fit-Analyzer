import { useId, useState } from "react";
import { sanitizeEvidenceItems } from "../utils/evidenceDisplay";

/**
 * Optional, collapsed-by-default display of transient, privacy-safe skill evidence
 * summaries. Renders nothing when `evidence` is absent or empty.
 */
function SkillEvidencePanel({ evidence }) {
    const [expanded, setExpanded] = useState(false);
    const panelId = useId();
    const items = sanitizeEvidenceItems(evidence);

    if (items.length === 0) {
        return null;
    }

    const countedCount = items.filter((item) => item.countsTowardMatch).length;
    const excludedCount = items.length - countedCount;

    return (
        <section
            className="skill-evidence-section"
            aria-label="Optional skill evidence summary"
        >
            <div className="skill-evidence-header">
                <div className="skill-evidence-heading">
                    <h2>🔍 Skill Evidence Summary</h2>
                    <p>
                        {countedCount} counted · {excludedCount} not counted (sanitized, no resume excerpts shown)
                    </p>
                </div>
                <button
                    type="button"
                    className="skill-evidence-toggle"
                    aria-expanded={expanded}
                    aria-controls={panelId}
                    onClick={() => setExpanded((prev) => !prev)}
                >
                    {expanded ? "Hide Details" : "Show Details"}
                </button>
            </div>

            {expanded && (
                <div id={panelId} className="skill-evidence-list">
                    {items.map((item) => (
                        <div
                            key={item.canonicalSkill}
                            className="skill-evidence-row"
                        >
                            <div className="skill-evidence-row-top">
                                <span className="skill-evidence-skill">
                                    {item.canonicalSkill}
                                </span>
                                <div className="skill-evidence-badges">
                                    {item.categoryLabel && (
                                        <span
                                            className={`skill-evidence-badge tone-${item.categoryTone}`}
                                        >
                                            {item.categoryLabel}
                                        </span>
                                    )}
                                    <span
                                        className={`skill-evidence-badge tone-${item.tierTone}`}
                                    >
                                        {item.tierLabel}
                                    </span>
                                    <span className="skill-evidence-meta">
                                        {item.sourceSection}
                                    </span>
                                    <span
                                        className={`skill-evidence-status ${
                                            item.countsTowardMatch
                                                ? "is-counted"
                                                : "is-excluded"
                                        }`}
                                    >
                                        {item.countsTowardMatch
                                            ? "Counted"
                                            : "Not counted"}
                                    </span>
                                </div>
                            </div>
                            <p className="skill-evidence-explanation">
                                {item.reasonLabel}: {item.explanation}
                            </p>
                        </div>
                    ))}
                </div>
            )}
        </section>
    );
}

export default SkillEvidencePanel;
