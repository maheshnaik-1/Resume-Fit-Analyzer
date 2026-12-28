package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.AnalysisComparisonDto;
import com.resumeanalyzer.dto.ComparisonRecordDto;
import com.resumeanalyzer.entity.ResumeHistory;
import com.resumeanalyzer.exception.ResourceNotFoundException;
import com.resumeanalyzer.repository.ResumeHistoryRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Compares any two analyses belonging to the authenticated user.
 * - Returns consistent 404 for both nonexistent and non-owned records (no record-existence disclosure).
 * - Automatically orders records chronologically (older = base, newer = target).
 * - Defensively parses historical result_json without throwing on malformed or legacy payloads.
 * - Reports strictly factual ATS score differences separate from claims of resume quality improvement.
 */
@Service
public class AnalysisComparisonService {

    private static final String NOT_FOUND_MESSAGE = "History record not found";

    private final ResumeHistoryRepository resumeHistoryRepository;
    private final ObjectMapper objectMapper;

    public AnalysisComparisonService(ResumeHistoryRepository resumeHistoryRepository, ObjectMapper objectMapper) {
        this.resumeHistoryRepository = resumeHistoryRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public AnalysisComparisonDto compareAnalyses(Long baseId, Long targetId, String ownerEmail) {
        if (baseId == null || targetId == null) {
            throw new IllegalArgumentException("Both baseId and targetId are required.");
        }
        if (baseId.equals(targetId)) {
            throw new IllegalArgumentException("Please select two different analyses to compare.");
        }

        String normalizedOwner = normalize(ownerEmail);
        if (normalizedOwner.isEmpty()) {
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }

        ResumeHistory first = findOwnedOrThrow404(baseId, normalizedOwner);
        ResumeHistory second = findOwnedOrThrow404(targetId, normalizedOwner);

        boolean reordered = isChronologicallyAfter(first, second);
        ResumeHistory older = reordered ? second : first;
        ResumeHistory newer = reordered ? first : second;

        List<String> warnings = new ArrayList<>();
        ComparisonRecordDto baseDto = toComparisonRecord(older, warnings, "Earlier analysis");
        ComparisonRecordDto targetDto = toComparisonRecord(newer, warnings, "Later analysis");

        boolean sameCompany = normalize(baseDto.company()).equals(normalize(targetDto.company()));
        boolean sameRole = normalize(baseDto.role()).equals(normalize(targetDto.role()));

        if (!sameCompany || !sameRole) {
            warnings.add(
                    "These analyses target different companies or roles. ATS scores may be calculated "
                            + "against different required job-skill denominators and are not directly equivalent."
            );
        }

        checkOptionBAlignmentWarning(baseDto, "Earlier analysis", warnings);
        checkOptionBAlignmentWarning(targetDto, "Later analysis", warnings);

        double scoreDelta = round2(targetDto.atsScore() - baseDto.atsScore());
        String trend = scoreDelta > 0.0 ? "higher" : scoreDelta < 0.0 ? "lower" : "unchanged";

        Map<String, String> baseMatched = toNormalizedSkillMap(baseDto.matchedSkills());
        Map<String, String> targetMatched = toNormalizedSkillMap(targetDto.matchedSkills());
        Map<String, String> baseMissing = toNormalizedSkillMap(baseDto.missingSkills());
        Map<String, String> targetMissing = toNormalizedSkillMap(targetDto.missingSkills());
        Map<String, String> baseDetected = toNormalizedSkillMap(baseDto.detectedSkills());
        Map<String, String> targetDetected = toNormalizedSkillMap(targetDto.detectedSkills());

        boolean canDiffMatched = baseDto.detailsAvailable() && targetDto.detailsAvailable();
        List<String> matchedGained = canDiffMatched ? difference(targetMatched, baseMatched) : Collections.emptyList();
        List<String> matchedLost = canDiffMatched ? difference(baseMatched, targetMatched) : Collections.emptyList();
        List<String> matchedInBoth = canDiffMatched ? intersection(targetMatched, baseMatched) : Collections.emptyList();
        List<String> stillMissing = canDiffMatched ? new ArrayList<>(targetMissing.values()) : Collections.emptyList();
        List<String> newlyMissing = canDiffMatched ? difference(targetMissing, baseMissing) : Collections.emptyList();

        boolean canDiffDetected = !baseDetected.isEmpty() || !targetDetected.isEmpty();
        List<String> detectedGained = (canDiffMatched && canDiffDetected)
                ? difference(targetDetected, baseDetected)
                : Collections.emptyList();
        List<String> detectedLost = (canDiffMatched && canDiffDetected)
                ? difference(baseDetected, targetDetected)
                : Collections.emptyList();

        String scoreSummary = buildScoreDifferenceSummary(scoreDelta, sameCompany && sameRole);

        return new AnalysisComparisonDto(
                baseDto,
                targetDto,
                reordered,
                scoreDelta,
                trend,
                sameCompany,
                sameRole,
                matchedGained,
                matchedLost,
                matchedInBoth,
                stillMissing,
                newlyMissing,
                detectedGained,
                detectedLost,
                scoreSummary,
                warnings
        );
    }

    private ResumeHistory findOwnedOrThrow404(Long id, String normalizedOwner) {
        ResumeHistory record = resumeHistoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(NOT_FOUND_MESSAGE));
        if (!normalizedOwner.equals(normalize(record.getEmail()))) {
            // Intentionally return 404 (not 403) so another user's record ID existence is never revealed.
            throw new ResourceNotFoundException(NOT_FOUND_MESSAGE);
        }
        return record;
    }

    private boolean isChronologicallyAfter(ResumeHistory a, ResumeHistory b) {
        String dateA = a.getAnalyzedAt() != null ? a.getAnalyzedAt().trim().replace("T", " ") : "";
        String dateB = b.getAnalyzedAt() != null ? b.getAnalyzedAt().trim().replace("T", " ") : "";
        int dateCmp = dateA.compareTo(dateB);
        if (dateCmp != 0) {
            return dateCmp > 0;
        }
        long idA = a.getId() != null ? a.getId() : 0L;
        long idB = b.getId() != null ? b.getId() : 0L;
        return idA > idB;
    }

    private ComparisonRecordDto toComparisonRecord(ResumeHistory record, List<String> warnings, String label) {
        double atsScore = round2(record.getAtsScore() != null ? record.getAtsScore() : 0.0);
        String company = record.getCompany() != null ? record.getCompany().trim() : "";
        String role = record.getRole() != null ? record.getRole().trim() : "";
        String analyzedAt = record.getAnalyzedAt() != null ? record.getAnalyzedAt() : "";

        String json = record.getResultJson();
        if (json == null || json.isBlank()) {
            warnings.add(label + " is missing detailed analysis JSON; only summary fields are compared.");
            return new ComparisonRecordDto(
                    record.getId(), company, role, atsScore, analyzedAt, "",
                    false, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
            );
        }

        try {
            JsonNode root = objectMapper.readTree(json);
            if (root == null || !root.isObject() || root.isEmpty()) {
                warnings.add(label + " contains empty analysis details; only summary fields are compared.");
                return new ComparisonRecordDto(
                        record.getId(), company, role, atsScore, analyzedAt, "",
                        false, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
                );
            }

            String filename = root.path("filename").isTextual() ? root.path("filename").asText("") : "";
            List<String> jobSkills = extractStringArray(root.get("job_skills"));
            List<String> matchedSkills = extractStringArray(root.get("matched_skills"));
            List<String> missingSkills = extractStringArray(root.get("missing_skills"));
            List<String> detectedSkills = extractStringArray(root.path("resume_summary").get("skills"));

            boolean hasSkillArrays = root.has("matched_skills") || root.has("missing_skills") || root.has("job_skills");
            if (!hasSkillArrays) {
                warnings.add(label + " uses an older format without skill arrays; skill diffs may be incomplete.");
            }

            return new ComparisonRecordDto(
                    record.getId(), company, role, atsScore, analyzedAt, filename,
                    hasSkillArrays, jobSkills, matchedSkills, missingSkills, detectedSkills
            );
        } catch (Exception ex) {
            warnings.add(label + " contains malformed analysis JSON; only summary fields are compared.");
            return new ComparisonRecordDto(
                    record.getId(), company, role, atsScore, analyzedAt, "",
                    false, Collections.emptyList(), Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
            );
        }
    }

    private void checkOptionBAlignmentWarning(ComparisonRecordDto dto, String label, List<String> warnings) {
        if (!dto.detailsAvailable() || dto.jobSkills().isEmpty()) {
            return;
        }
        double expected = round2((dto.matchedSkills().size() * 100.0) / dto.jobSkills().size());
        if (Math.abs(expected - dto.atsScore()) > 0.5) {
            warnings.add(
                    label + " appears to be saved under an earlier scoring formula; stored ATS score is preserved without recalculation."
            );
        }
    }

    private List<String> extractStringArray(JsonNode node) {
        if (node == null || !node.isArray()) {
            return Collections.emptyList();
        }
        Map<String, String> unique = new LinkedHashMap<>();
        for (JsonNode item : node) {
            if (item != null && item.isTextual()) {
                String value = item.asText().trim();
                if (!value.isEmpty()) {
                    unique.putIfAbsent(normalize(value), value);
                }
            }
        }
        return new ArrayList<>(unique.values());
    }

    private Map<String, String> toNormalizedSkillMap(List<String> skills) {
        Map<String, String> map = new LinkedHashMap<>();
        if (skills == null) {
            return map;
        }
        for (String skill : skills) {
            if (skill != null) {
                String trimmed = skill.trim();
                if (!trimmed.isEmpty()) {
                    map.putIfAbsent(normalize(trimmed), trimmed);
                }
            }
        }
        return map;
    }

    private List<String> difference(Map<String, String> left, Map<String, String> right) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> entry : left.entrySet()) {
            if (!right.containsKey(entry.getKey())) {
                out.add(entry.getValue());
            }
        }
        return out;
    }

    private List<String> intersection(Map<String, String> left, Map<String, String> right) {
        List<String> out = new ArrayList<>();
        for (Map.Entry<String, String> entry : left.entrySet()) {
            if (right.containsKey(entry.getKey())) {
                out.add(entry.getValue());
            }
        }
        return out;
    }

    private String buildScoreDifferenceSummary(double scoreDelta, boolean sameTarget) {
        String abs = String.format(Locale.US, "%.2f", Math.abs(scoreDelta));
        String prefix;
        if (scoreDelta > 0.0) {
            prefix = "ATS score is " + abs + " percentage points higher in the later analysis.";
        } else if (scoreDelta < 0.0) {
            prefix = "ATS score is " + abs + " percentage points lower in the later analysis.";
        } else {
            prefix = "ATS score is unchanged between the two analyses.";
        }
        if (sameTarget) {
            return prefix + " Score difference reflects recorded requirement matching and does not by itself measure overall resume quality.";
        }
        return prefix + " Because the target company or role differs, score difference should not be interpreted as direct resume improvement.";
    }

    private String normalize(String value) {
        return value != null ? value.trim().toLowerCase(Locale.ROOT) : "";
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value)
                .setScale(2, RoundingMode.HALF_EVEN)
                .doubleValue();
    }
}
