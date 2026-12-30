import { useRef, useState } from "react";
import { apiFetch } from "../utils/api";
import { buildUploadFormData, validateUploadSelection } from "../utils/uploadRequest";
import { useToast } from "../context/ToastContext";

function useResumeAnalysis({
    initialResult = null,
    file,
    setFile,
    company,
    role,
    jobDescription,
    includeEvidence = false,
    fileInputRef,
    fetchHistory,
    fetchDashboardStats,
    fetchNotifications,
    setIsHistoryPreview,
}) {
    const { toast } = useToast();
    const [loading, setLoading] = useState(false);
    const [loadingStep, setLoadingStep] = useState("");
    const [result, setResult] = useState(initialResult);
    const [successMessage, setSuccessMessage] = useState("");
    const inFlightRef = useRef(false);

    const clearStaleResult = () => {
        setResult(null);
        if (setIsHistoryPreview) {
            setIsHistoryPreview(false);
        }
    };

    const analyzeResume = async () => {
        // Synchronous guard prevents duplicate concurrent uploads before React re-renders.
        if (inFlightRef.current || loading) {
            return;
        }

        const validation = validateUploadSelection({ file, company, role });
        if (!validation.ok) {
            toast.warning(validation.message);
            return;
        }

        const formData = buildUploadFormData({
            file,
            jobDescription,
            company,
            role,
            includeEvidence,
        });

        inFlightRef.current = true;

        try {
            setLoading(true);
            setSuccessMessage("");

            setLoadingStep("📤 Uploading Resume...");
            await new Promise((resolve) => setTimeout(resolve, 300));

            setLoadingStep("📄 Reading Resume...");
            await new Promise((resolve) => setTimeout(resolve, 300));

            setLoadingStep("🧠 Extracting Skills...");
            await new Promise((resolve) => setTimeout(resolve, 300));

            setLoadingStep("📊 Calculating ATS Score...");
            await new Promise((resolve) => setTimeout(resolve, 300));

            setLoadingStep("🎯 Matching Suitable Roles...");
            await new Promise((resolve) => setTimeout(resolve, 300));

            const response = await apiFetch("/upload", {
                method: "POST",
                body: formData,
            });

            const data = await response.json().catch(() => ({}));

            if (!response.ok) {
                clearStaleResult();
                toast.error(data.detail || data.message || "Failed to analyze resume.");
                return;
            }

            setLoadingStep("✅ Finalizing Report...");
            setResult(data);
            if (setIsHistoryPreview) {
                setIsHistoryPreview(false);
            }

            await fetchHistory();
            await fetchDashboardStats();
            await fetchNotifications();

            toast.success("Resume analyzed successfully.");
            setFile(null);

            if (fileInputRef.current) {
                fileInputRef.current.value = "";
            }
        } catch (error) {
            console.error(error);
            clearStaleResult();
            toast.error("Backend connection failed. Please try again.");
        } finally {
            inFlightRef.current = false;
            setLoading(false);
            setLoadingStep("");
        }
    };

    return {
        loading,
        loadingStep,
        setLoading,
        result,
        setResult,
        successMessage,
        setSuccessMessage,
        analyzeResume,
    };
}

export default useResumeAnalysis;
