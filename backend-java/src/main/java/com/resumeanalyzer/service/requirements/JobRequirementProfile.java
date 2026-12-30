package com.resumeanalyzer.service.requirements;

import java.util.List;

public record JobRequirementProfile(
        List<ExperienceRequirement> experienceRequirements,
        List<EducationRequirement> educationRequirements,
        List<CertificationRequirement> certificationRequirements,
        List<RequirementComparisonItem> comparisonResults
) {
    public JobRequirementProfile {
        experienceRequirements = experienceRequirements != null ? List.copyOf(experienceRequirements) : List.of();
        educationRequirements = educationRequirements != null ? List.copyOf(educationRequirements) : List.of();
        certificationRequirements = certificationRequirements != null ? List.copyOf(certificationRequirements) : List.of();
        comparisonResults = comparisonResults != null ? List.copyOf(comparisonResults) : List.of();
    }

    public static JobRequirementProfile empty() {
        return new JobRequirementProfile(List.of(), List.of(), List.of(), List.of());
    }
}
