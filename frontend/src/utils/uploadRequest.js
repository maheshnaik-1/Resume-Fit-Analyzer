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
