export const MAX_UPLOAD_BYTES = 5 * 1024 * 1024; // 5 MB

/**
 * Validates the selected upload inputs before submitting `POST /upload`.
 * Returns `{ ok: true }` or `{ ok: false, message: string }`.
 */
export function validateUploadSelection({ file, company, role }) {
    if (!file) {
        return { ok: false, message: "Please upload a resume PDF." };
    }

    // Guard against route-restored filename stubs ({ name }) that are not actual File/Blob payloads.
    const isBinaryUpload =
        (typeof Blob !== "undefined" && file instanceof Blob) ||
        (typeof file.size === "number" && typeof file.arrayBuffer === "function");

    if (!isBinaryUpload) {
        return {
            ok: false,
            message: "Please re-select your resume PDF before analyzing.",
        };
    }

    const name = typeof file.name === "string" ? file.name.trim() : "";
    if (!name.toLowerCase().endsWith(".pdf")) {
        return {
            ok: false,
            message: "Invalid file format. Only PDF documents (.pdf) are supported.",
        };
    }

    if (file.size <= 0) {
        return {
            ok: false,
            message: "The uploaded file is empty. Please upload a valid resume PDF.",
        };
    }

    if (file.size > MAX_UPLOAD_BYTES) {
        return {
            ok: false,
            message: "File size exceeds the 5 MB limit. Please upload a smaller PDF.",
        };
    }

    if (!company || !String(company).trim()) {
        return { ok: false, message: "Please select a company." };
    }

    if (!role || !String(role).trim()) {
        return { ok: false, message: "Please select a role." };
    }

    return { ok: true };
}

/**
 * Builds the multipart FormData payload for `POST /upload`.
 * Preserves the exact existing 4-field payload when `includeEvidence` is not strictly `true`.
 */
export function buildUploadFormData({
    file,
    jobDescription,
    company,
    role,
    includeEvidence = false,
}) {
    const formData = new FormData();
    formData.append("file", file);
    formData.append("job_description", jobDescription);
    formData.append("company", company);
    formData.append("role", role);

    if (includeEvidence === true) {
        formData.append("includeEvidence", "true");
    }

    return formData;
}
