package com.resumeanalyzer.catalog;

import java.util.Objects;

/**
 * Immutable typed definition of a single skill alias mapping in {@link SkillCatalog}.
 */
public record SkillAliasRule(
        String alias,
        String canonicalSkill,
        AliasMatchType matchType,
        AliasScope scope,
        boolean caseSensitive,
        String guardRuleId,
        String notes
) {
    public SkillAliasRule {
        if (alias == null || alias.isBlank()) {
            throw new IllegalArgumentException("alias must not be null or blank");
        }
        if (canonicalSkill == null || canonicalSkill.isBlank()) {
            throw new IllegalArgumentException("canonicalSkill must not be null or blank");
        }
        Objects.requireNonNull(matchType, "matchType must not be null");
        Objects.requireNonNull(scope, "scope must not be null");
    }
}
