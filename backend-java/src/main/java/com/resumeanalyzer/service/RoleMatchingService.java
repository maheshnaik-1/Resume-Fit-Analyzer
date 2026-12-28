package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.dto.RoleMatchDto;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class RoleMatchingService {

    public static final int DEFAULT_TOP_N = 3;

    private final SkillEngineService skillEngineService;
    private final AtsScoringService atsScoringService;

    public RoleMatchingService(SkillEngineService skillEngineService, AtsScoringService atsScoringService) {
        this.skillEngineService = Objects.requireNonNull(skillEngineService, "skillEngineService must not be null");
        this.atsScoringService = Objects.requireNonNull(atsScoringService, "atsScoringService must not be null");
    }

    public List<RoleMatchDto> matchRoles(List<String> detectedSkills) {
        return matchRoles(detectedSkills, DEFAULT_TOP_N);
    }

    public List<RoleMatchDto> matchRoles(List<String> detectedSkills, int topN) {
        List<RoleMatchDto> scoredRoles = new ArrayList<>();

        for (Map.Entry<String, List<String>> entry : RoleCatalog.ROLE_SKILLS.entrySet()) {
            String role = entry.getKey();
            List<String> requiredSkills = entry.getValue();

            if (requiredSkills == null || requiredSkills.isEmpty()) {
                continue;
            }

            List<String> uniqueRequired = new ArrayList<>(new LinkedHashSet<>(requiredSkills));
            List<String> matchedSkills = skillEngineService.calculateMatchedSkills(uniqueRequired, detectedSkills);
            double matchScore = atsScoringService.calculateRoleMatchPercentage(matchedSkills.size(), uniqueRequired.size());

            scoredRoles.add(new RoleMatchDto(role, matchScore));
        }

        // Sort descending by matchScore, then alphabetically by role name for stable ranking
        scoredRoles.sort((a, b) -> {
            int scoreCompare = Double.compare(b.getMatchScore(), a.getMatchScore());
            if (scoreCompare != 0) {
                return scoreCompare;
            }
            return a.getRole().compareTo(b.getRole());
        });

        int size = scoredRoles.size();
        int limit = (topN >= 0)
                ? Math.min(topN, size)
                : Math.max(0, size + topN);

        return new ArrayList<>(scoredRoles.subList(0, limit));
    }

    public List<String> extractRecommendedRoles(List<RoleMatchDto> topMatches) {
        if (topMatches == null || topMatches.isEmpty()) {
            return Collections.emptyList();
        }
        return topMatches.stream()
                .map(RoleMatchDto::getRole)
                .collect(Collectors.toList());
    }
}
