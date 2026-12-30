package com.resumeanalyzer.dto;

import java.util.List;

/**
 * Backward-compatible container for non-skill job-requirement comparisons
 * (experience, education, and certifications).
 * <p>
 * Informational only: never alters ATS Option B scoring or role matching.
 */
public record RequirementAnalysisDto(
        List<RequirementComparisonDto> experience,
        List<RequirementComparisonDto> education,
        List<RequirementComparisonDto> certifications
) {
    public RequirementAnalysisDto {
        experience = experience != null ? List.copyOf(experience) : List.of();
        education = education != null ? List.copyOf(education) : List.of();
        certifications = certifications != null ? List.copyOf(certifications) : List.of();
    }

    public static RequirementAnalysisDto empty() {
        return new RequirementAnalysisDto(List.of(), List.of(), List.of());
    }
}
