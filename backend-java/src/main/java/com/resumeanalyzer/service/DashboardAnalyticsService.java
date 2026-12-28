package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.AtsTrendPointDto;
import com.resumeanalyzer.dto.CompanyStatDto;
import com.resumeanalyzer.dto.DashboardAnalyticsDto;
import com.resumeanalyzer.dto.RoleStatDto;
import com.resumeanalyzer.dto.SkillFrequencyDto;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class DashboardAnalyticsService {

    private static final int MAX_GROUP_ITEMS = 12;
    private static final int MAX_MISSING_SKILLS = 10;

    private final ResumeHistoryRepository resumeHistoryRepository;
    private final ObjectMapper objectMapper;

    public DashboardAnalyticsService(ResumeHistoryRepository resumeHistoryRepository, ObjectMapper objectMapper) {
        this.resumeHistoryRepository = resumeHistoryRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public DashboardAnalyticsDto getAnalytics(String email) {
        String normalizedEmail = normalize(email);
        if (normalizedEmail.isEmpty()) {
            return emptyAnalytics();
        }

        List<ResumeHistory> records = resumeHistoryRepository.findByEmailOrderByAnalyzedAtDesc(normalizedEmail);
        if (records == null || records.isEmpty()) {
            return emptyAnalytics();
        }

        // Sort chronologically (older -> newer) for trend lines and "latest score" accuracy.
        List<ResumeHistory> chronological = new ArrayList<>(records);
        Collections.reverse(chronological);

        int totalAnalyses = chronological.size();
        double sumScores = 0.0;
        double maxScore = 0.0;

        List<AtsTrendPointDto> atsTrend = new ArrayList<>(totalAnalyses);
        Map<String, GroupAccumulator> companyGroups = new LinkedHashMap<>();
        Map<String, GroupAccumulator> roleGroups = new LinkedHashMap<>();
        Map<String, SkillAccumulator> missingSkillCounts = new LinkedHashMap<>();
        int recordsWithSkillData = 0;

        for (ResumeHistory record : chronological) {
            double score = round2(record.getAtsScore() != null ? record.getAtsScore() : 0.0);
            sumScores += score;
            if (score > maxScore) {
                maxScore = score;
            }

            String companyDisplay = cleanDisplay(record.getCompany());
            String roleDisplay = cleanDisplay(record.getRole());

            atsTrend.add(new AtsTrendPointDto(
                    record.getId(),
                    record.getAnalyzedAt() != null ? record.getAnalyzedAt() : "",
                    companyDisplay,
                    roleDisplay,
                    score
            ));

            if (!companyDisplay.isEmpty()) {
                companyGroups.computeIfAbsent(normalize(companyDisplay), k -> new GroupAccumulator(companyDisplay))
                        .add(score);
            }
            if (!roleDisplay.isEmpty()) {
                roleGroups.computeIfAbsent(normalize(roleDisplay), k -> new GroupAccumulator(roleDisplay))
                        .add(score);
            }

            Set<String> missingInRecord = extractMissingSkills(record.getResultJson());
            if (missingInRecord != null) {
                recordsWithSkillData += 1;
                for (String skill : missingInRecord) {
                    String key = normalize(skill);
                    missingSkillCounts.computeIfAbsent(key, k -> new SkillAccumulator(skill))
                            .increment();
                }
            }
        }

        double averageScore = round2(sumScores / totalAnalyses);
        double highestScore = round2(maxScore);
        double firstScore = atsTrend.get(0).atsScore();
        double latestScore = atsTrend.get(totalAnalyses - 1).atsScore();
        Double scoreChangeFromFirst = totalAnalyses >= 2 ? round2(latestScore - firstScore) : null;

        List<CompanyStatDto> companyStats = companyGroups.values().stream()
                .map(acc -> new CompanyStatDto(
                        acc.displayName,
                        acc.count,
                        round2(acc.sum / acc.count),
                        round2(acc.max),
                        round2(acc.latest)
                ))
                .sorted(Comparator.comparingLong(CompanyStatDto::count).reversed()
                        .thenComparing(CompanyStatDto::company, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_GROUP_ITEMS)
                .toList();

        List<RoleStatDto> roleStats = roleGroups.values().stream()
                .map(acc -> new RoleStatDto(
                        acc.displayName,
                        acc.count,
                        round2(acc.sum / acc.count),
                        round2(acc.max),
                        round2(acc.latest)
                ))
                .sorted(Comparator.comparingLong(RoleStatDto::count).reversed()
                        .thenComparing(RoleStatDto::role, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_GROUP_ITEMS)
                .toList();

        final int validSkillRecords = recordsWithSkillData;
        List<SkillFrequencyDto> topMissingSkills = validSkillRecords == 0
                ? Collections.emptyList()
                : missingSkillCounts.values().stream()
                .map(acc -> new SkillFrequencyDto(
                        acc.displayName,
                        acc.count,
                        round2((acc.count * 100.0) / validSkillRecords)
                ))
                .sorted(Comparator.comparingLong(SkillFrequencyDto::count).reversed()
                        .thenComparing(SkillFrequencyDto::skill, String.CASE_INSENSITIVE_ORDER))
                .limit(MAX_MISSING_SKILLS)
                .toList();

        DashboardAnalyticsDto.Overview overview = new DashboardAnalyticsDto.Overview(
                totalAnalyses,
                highestScore,
                averageScore,
                companyGroups.size(),
                roleGroups.size(),
                latestScore,
                scoreChangeFromFirst
        );
        DashboardAnalyticsDto.SkillCoverage coverage = new DashboardAnalyticsDto.SkillCoverage(
                totalAnalyses,
                recordsWithSkillData,
                totalAnalyses - recordsWithSkillData
        );

        return new DashboardAnalyticsDto(overview, atsTrend, companyStats, roleStats, topMissingSkills, coverage);
    }

    private Set<String> extractMissingSkills(String resultJson) {
        if (resultJson == null || resultJson.isBlank()) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(resultJson);
            if (root == null || !root.isObject() || !root.has("missing_skills")) {
                return null;
            }
            JsonNode missingNode = root.get("missing_skills");
            if (!missingNode.isArray()) {
                return null;
            }
            Set<String> skills = new LinkedHashSet<>();
            Set<String> seenKeys = new LinkedHashSet<>();
            for (JsonNode item : missingNode) {
                if (item != null && item.isTextual()) {
                    String value = item.asText().trim();
                    String key = normalize(value);
                    if (!key.isEmpty() && seenKeys.add(key)) {
                        skills.add(value);
                    }
                }
            }
            return skills;
        } catch (Exception ex) {
            return null;
        }
    }

    private DashboardAnalyticsDto emptyAnalytics() {
        return new DashboardAnalyticsDto(
                new DashboardAnalyticsDto.Overview(0, 0.0, 0.0, 0, 0, null, null),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                new DashboardAnalyticsDto.SkillCoverage(0, 0, 0)
        );
    }

    private String cleanDisplay(String raw) {
        if (raw == null) {
            return "";
        }
        return raw.trim().replaceAll("\\s+", " ");
    }

    private String normalize(String value) {
        return value != null ? value.trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT) : "";
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_EVEN)
                .doubleValue();
    }

    private static final class GroupAccumulator {
        final String displayName;
        long count = 0;
        double sum = 0.0;
        double max = 0.0;
        double latest = 0.0;

        GroupAccumulator(String displayName) {
            this.displayName = displayName;
        }

        void add(double score) {
            count += 1;
            sum += score;
            if (score > max) {
                max = score;
            }
            latest = score;
        }
    }

    private static final class SkillAccumulator {
        final String displayName;
        long count = 0;

        SkillAccumulator(String displayName) {
            this.displayName = displayName;
        }

        void increment() {
            count += 1;
        }
    }
}
