package com.resumeanalyzer.dto;

import java.util.List;

public record DashboardAnalyticsDto(
        Overview overview,
        List<AtsTrendPointDto> atsTrend,
        List<CompanyStatDto> companyStats,
        List<RoleStatDto> roleStats,
        List<SkillFrequencyDto> topMissingSkills,
        SkillCoverage skillAnalyticsCoverage
) {
    public record Overview(
            int totalAnalyses,
            double highestScore,
            double averageScore,
            int distinctCompanies,
            int distinctRoles,
            Double latestScore,
            Double scoreChangeFromFirst
    ) {}

    public record SkillCoverage(
            int totalRecords,
            int recordsWithSkillData,
            int skippedMalformedOrLegacy
    ) {}
}
