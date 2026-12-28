package com.resumeanalyzer.dto;

import java.util.List;

public record AnalysisComparisonDto(
        ComparisonRecordDto base,
        ComparisonRecordDto target,
        boolean chronologicallyReordered,
        double scoreDelta,
        String trend,
        boolean sameCompany,
        boolean sameRole,
        List<String> matchedSkillsGained,
        List<String> matchedSkillsLost,
        List<String> matchedInBoth,
        List<String> stillMissing,
        List<String> newlyMissing,
        List<String> detectedSkillsGained,
        List<String> detectedSkillsLost,
        String scoreDifferenceSummary,
        List<String> warnings
) {}
