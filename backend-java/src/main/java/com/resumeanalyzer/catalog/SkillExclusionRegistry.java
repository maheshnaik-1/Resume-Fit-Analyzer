package com.resumeanalyzer.catalog;

import java.util.List;
import java.util.Locale;

/**
 * Registry of distinct-technology groups used solely to prevent cross-technology alias confusion.
 * <p>
 * <strong>Important semantics:</strong>
 * <ul>
 *   <li>Different technologies in the same group are <em>not</em> synonyms or aliases for one another.</li>
 *   <li>A candidate <em>may</em> legitimately possess multiple technologies from the same group simultaneously
 *       (for example, both AWS and Azure, both Java and JavaScript, or both React and Angular).</li>
 *   <li>Rules in this registry never suppress or remove legitimate candidate skills.</li>
 *   <li>In Phase 3.4b this registry remains metadata and invariant-test infrastructure only.</li>
 * </ul>
 */
public final class SkillExclusionRegistry {

    private SkillExclusionRegistry() {
    }

    public static final List<DistinctTechnologyGroup> DISTINCT_TECHNOLOGY_GROUPS = List.of(
            new DistinctTechnologyGroup(
                    "EXC_JAVA_VS_JS",
                    "Programming Languages",
                    List.of("Java", "JavaScript"),
                    "Distinct languages with misleadingly similar names; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_C_FAMILY",
                    "Programming Languages",
                    List.of("C", "C++", "C#"),
                    "Distinct C-family languages with different paradigms and runtimes; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_CLOUD_PROVIDERS",
                    "Cloud Providers",
                    List.of("AWS", "Azure", "GCP"),
                    "Distinct cloud platforms with different service and IAM models; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_FRONTEND_FRAMEWORKS",
                    "Frontend Frameworks",
                    List.of("React", "Angular", "Vue.js"),
                    "Distinct frontend frameworks with different APIs and ecosystems; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_DATABASES",
                    "Databases",
                    List.of("MySQL", "PostgreSQL", "MongoDB", "SQL Server", "Oracle Database"),
                    "Distinct relational and NoSQL database engines; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_ML_FRAMEWORKS",
                    "Machine Learning Frameworks",
                    List.of("TensorFlow", "PyTorch", "Scikit-learn"),
                    "Distinct machine learning and deep learning libraries; aliases must not cross-resolve"
            ),
            new DistinctTechnologyGroup(
                    "EXC_SCRIPTING_LANGS",
                    "Programming Languages",
                    List.of("Python", "Ruby", "PHP"),
                    "Distinct server-side scripting languages; aliases must not cross-resolve"
            )
    );

    /**
     * @deprecated Use {@link #DISTINCT_TECHNOLOGY_GROUPS}; retained for backward compatibility.
     */
    @Deprecated(forRemoval = false)
    public static final List<ExclusionGroup> EXCLUSION_GROUPS = DISTINCT_TECHNOLOGY_GROUPS.stream()
            .map(g -> new ExclusionGroup(g.groupId(), g.domain(), g.distinctSkills(), g.rationale()))
            .toList();

    /**
     * Returns true when two distinct skill labels belong to the same {@link DistinctTechnologyGroup},
     * meaning neither should be treated as an alias/synonym of the other (both may still coexist on a resume).
     */
    public static boolean areDistinctTechnologies(String skillA, String skillB) {
        if (skillA == null || skillB == null) {
            return false;
        }
        String normA = skillA.trim().toLowerCase(Locale.ROOT);
        String normB = skillB.trim().toLowerCase(Locale.ROOT);
        if (normA.isEmpty() || normB.isEmpty() || normA.equals(normB)) {
            return false;
        }
        for (DistinctTechnologyGroup group : DISTINCT_TECHNOLOGY_GROUPS) {
            boolean hasA = false;
            boolean hasB = false;
            for (String member : group.distinctSkills()) {
                String normMember = member.trim().toLowerCase(Locale.ROOT);
                if (normMember.equals(normA)) {
                    hasA = true;
                } else if (normMember.equals(normB)) {
                    hasB = true;
                }
                if (hasA && hasB) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * Backward-compatible alias for {@link #areDistinctTechnologies(String, String)}.
     *
     * @deprecated Name implies mutual coexistence exclusion; use {@link #areDistinctTechnologies(String, String)}.
     */
    @Deprecated(forRemoval = false)
    public static boolean areMutuallyExclusive(String skillA, String skillB) {
        return areDistinctTechnologies(skillA, skillB);
    }
}
