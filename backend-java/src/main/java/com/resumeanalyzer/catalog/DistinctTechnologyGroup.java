package com.resumeanalyzer.catalog;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Immutable group of distinct technologies whose aliases must never cross-resolve to each other.
 * <p>
 * <strong>Semantics:</strong> Membership in the same group does <em>not</em> mean a candidate
 * cannot possess multiple technologies simultaneously (e.g., a candidate may legitimately know
 * both AWS and Azure, or both Java and JavaScript). These groups exist solely to prevent
 * cross-technology alias confusion and to validate catalog invariants.
 */
public record DistinctTechnologyGroup(
        String groupId,
        String domain,
        List<String> distinctSkills,
        String rationale
) {
    public DistinctTechnologyGroup {
        if (groupId == null || groupId.isBlank()) {
            throw new IllegalArgumentException("groupId must not be null or blank");
        }
        if (domain == null || domain.isBlank()) {
            throw new IllegalArgumentException("domain must not be null or blank");
        }
        if (distinctSkills == null || distinctSkills.size() < 2) {
            throw new IllegalArgumentException("distinctSkills must contain at least 2 entries");
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String skill : distinctSkills) {
            if (skill == null || skill.isBlank()) {
                throw new IllegalArgumentException("distinctSkills must not contain null or blank entries");
            }
            if (!seen.add(skill.trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException("distinctSkills must not contain duplicates: " + skill);
            }
        }
        distinctSkills = List.copyOf(distinctSkills);
        if (rationale == null || rationale.isBlank()) {
            throw new IllegalArgumentException("rationale must not be null or blank");
        }
    }
}
