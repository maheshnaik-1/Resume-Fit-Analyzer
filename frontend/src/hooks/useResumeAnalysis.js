import { useState } from "react";
import { apiFetch } from "../utils/api";
import { buildUploadFormData } from "../utils/uploadRequest";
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

    const analyzeResume = async () => {
        if (!file) {
            toast.warning("Please upload a resume PDF.");
            return;
        }

        if (!company) {
            toast.warning("Please select a company.");
            return;
        }

        if (!role) {
            toast.warning("Please select a role.");
            return;
        }

        const formData = buildUploadFormData({
            file,
            jobDescription,
            company,
            role,
            includeEvidence,
        });

        try {
            setLoading(true);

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
                toast.error(data.detail || data.message || "Failed to analyze resume.");
                setLoading(false);
                setLoadingStep("");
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
            setLoading(false);
            setLoadingStep("");
            setFile(null);

            if (fileInputRef.current) {
                fileInputRef.current.value = "";
            }
        } catch (error) {
            console.error(error);
            toast.error("Backend connection failed. Please try again.");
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
