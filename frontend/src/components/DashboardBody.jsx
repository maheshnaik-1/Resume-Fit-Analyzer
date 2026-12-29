import { useId } from "react";
import CompanySelector from "./CompanySelector";
import RoleSelector from "./RoleSelector";
import RequiredSkills from "./RequiredSkills";
import ResumeUploader from "./ResumeUploader";
import AnalyzeButton from "./AnalyzeButton";
import ResultsSection from "./ResultsSection";
import HeroPlaceholder from "./HeroPlaceholder";
import DashboardSkeleton from "./DashboardSkeleton";
import { formatNotificationTimestamp } from "../utils/notificationUtils";

function DashboardBody({
    showResults,
    loading,
    loadingStep,
    result,

    isHistoryPreview = false,
    previewMeta = null,
    onRestoreSetup,
    onClosePreview,
    onResetSetup,

    company,
    setCompany,

    role,
    setRole,

    requiredSkills,
    setRequiredSkills,

    setJobDescription,

    includeEvidence = false,
    setIncludeEvidence,

    file,
    setFile,
    fileInputRef,

    analyzeResume,
    successMessage,

    jobDescriptions,
    companyRoles
}) {
    const evidenceCheckboxId = useId();
    const evidenceHintId = useId();
    const hasSetupInput = Boolean(
        company ||
        role ||
        file ||
        result ||
        includeEvidence ||
        (Array.isArray(requiredSkills) && requiredSkills.length > 0)
    );
    const previewCompany =
        previewMeta?.company || result?.company || result?.target_company || "Unknown company";
    const previewRole =
        previewMeta?.role || result?.role || result?.target_role || "Unknown role";
    const previewDate = previewMeta?.analyzedAt
        ? formatNotificationTimestamp(previewMeta.analyzedAt)
        : "";

    return (

<div className="dashboard-grid">

    <div className={`analysis-setup-card ${loading ? "loading-sidebar" : ""}`}>

        <div className="setup-header">
            <div className="setup-header-copy">
                <h2>⚡ Analysis Setup</h2>
                <p>Select target role & upload resume</p>
            </div>
            {onResetSetup && (
                <button
                    type="button"
                    className="setup-reset-btn"
                    onClick={onResetSetup}
                    disabled={loading || !hasSetupInput}
                    aria-label="Reset analysis setup and active result"
                    title="Clear company, role, required skills, selected file, and active result"
                >
                    Reset
                </button>
            )}
        </div>

        <div className="setup-grid">

            <div className="setup-field">
                <CompanySelector
                    company={company}
                    setCompany={setCompany}
                    setRole={setRole}
                    setJobDescription={setJobDescription}
                    setRequiredSkills={setRequiredSkills}
                    loading={loading}
                />
            </div>

            <div className="setup-field">
                <RoleSelector
                    company={company}
                    role={role}
                    setRole={setRole}
                    jobDescriptions={jobDescriptions}
                    companyRoles={companyRoles}
                    setRequiredSkills={setRequiredSkills}
                    setJobDescription={setJobDescription}
                    loading={loading}
                />
            </div>

            <div className="setup-field">
                <RequiredSkills
                    requiredSkills={requiredSkills}
                />
            </div>

        </div>

        <div className="setup-row-bottom">

            <div className="setup-resume-tile">
                <ResumeUploader
                    file={file}
                    setFile={setFile}
                    fileInputRef={fileInputRef}
                    loading={loading}
                />
            </div>

            <div className="setup-action-tile">
                <AnalyzeButton
                    analyzeResume={analyzeResume}
                    loading={loading}
                    loadingStep={loadingStep}
                    successMessage={successMessage}
                />
            </div>

        </div>

        <div className="setup-evidence-option">
            <label
                className="setup-evidence-label"
                htmlFor={evidenceCheckboxId}
            >
                <input
                    id={evidenceCheckboxId}
                    type="checkbox"
                    checked={Boolean(includeEvidence)}
                    onChange={(e) => setIncludeEvidence?.(e.target.checked)}
                    disabled={loading}
                    aria-describedby={evidenceHintId}
                />
                <span>Show skill evidence</span>
            </label>
            <span id={evidenceHintId} className="setup-evidence-hint">
                Displays how detected skills were supported by resume sections. Not saved to history.
            </span>
        </div>

    </div>

    <div className="results-area">

        <div className="right-panel">

            {loading ? (

                <DashboardSkeleton />

            ) : result ? (

                <div
                    className={`results-transition ${
                        showResults ? "show" : ""
                    }`}
                >
                    {isHistoryPreview && (
                        <div className="preview-banner" role="status" aria-label="Saved analysis preview">
                            <div className="preview-banner-info">
                                <span className="preview-banner-badge">Saved Analysis</span>
                                <span className="preview-banner-meta">
                                    <strong>{previewCompany}</strong>
                                    {" · "}
                                    <span>{previewRole}</span>
                                    {previewDate && (
                                        <>
                                            {" · "}
                                            <span className="preview-banner-date">{previewDate}</span>
                                        </>
                                    )}
                                </span>
                            </div>
                            <div className="preview-banner-actions">
                                {onRestoreSetup && (
                                    <button
                                        type="button"
                                        className="preview-banner-btn preview-banner-btn-primary"
                                        onClick={onRestoreSetup}
                                    >
                                        Restore Setup
                                    </button>
                                )}
                                {onClosePreview && (
                                    <button
                                        type="button"
                                        className="preview-banner-btn"
                                        onClick={onClosePreview}
                                    >
                                        Close Preview
                                    </button>
                                )}
                            </div>
                        </div>
                    )}
                    <ResultsSection
                        result={result}
                    />
                </div>

            ) : (

                <HeroPlaceholder
                    file={file}
                    fileInputRef={fileInputRef}
                />

            )}

        </div>

        <div className="setup-evidence-option">
            <label
                className="setup-evidence-label"
                htmlFor={evidenceCheckboxId}
            >
                <input
                    id={evidenceCheckboxId}
                    type="checkbox"
                    checked={Boolean(includeEvidence)}
                    onChange={(e) => setIncludeEvidence?.(e.target.checked)}
                    disabled={loading}
                    aria-describedby={evidenceHintId}
                />
                <span>Show skill evidence</span>
            </label>
            <span id={evidenceHintId} className="setup-evidence-hint">
                Displays how detected skills were supported by resume sections. Not saved to history.
            </span>
        </div>

    </div>

</div>

    );
}

export default DashboardBody;