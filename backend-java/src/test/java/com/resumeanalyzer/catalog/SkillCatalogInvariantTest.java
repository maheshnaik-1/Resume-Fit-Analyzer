package com.resumeanalyzer.catalog;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SkillCatalogInvariantTest {

    private static final List<String> EXPECTED_KEY_ORDER = List.of(
            "Java", "Python", "C", "C++", "JavaScript",
            "HTML", "CSS", "React", "Node.js", "FastAPI",
            "Spring Boot", "Hibernate", "REST API", "MySQL", "MongoDB",
            "SQL", "Git", "Docker", "Kubernetes", "CI/CD",
            "AWS", "Azure", "Cloud Computing", "Cloud Architecture",
            "Pandas", "Statistics", "Power BI", "Data Visualization",
            "Machine Learning", "Deep Learning", "TensorFlow", "PyTorch", "NLP",
            "ETL", "Data Warehousing", "Data Processing",
            "OOP", "Algorithms", "Data Structures", "DSA", "Problem Solving",
            "Manual Testing", "Selenium", "JUnit", "Bug Tracking",
            "Swift", "SwiftUI", "UIKit", "Objective-C", "Xcode", "iOS Development",
            "Embedded C", "Microcontrollers", "RTOS", "Debugging",
            "Responsive Design", "Communication", "Requirement Analysis", "Documentation",
            "Cyber Security", "SIEM", "Risk Assessment", "Spark", "Bootstrap", "System Design",
            "PostgreSQL", "TypeScript", "Next.js", "Vue.js", "Express.js", "GCP", "Scikit-learn"
    );

    @Test
    void catalogVersionAndCountsMatchBaseline() {
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
        assertEquals(72, SkillCatalog.ALIAS_RULES_BY_SKILL.size());
        assertEquals(EXPECTED_KEY_ORDER, List.copyOf(SkillCatalog.SKILL_ALIASES.keySet()));
        assertEquals(EXPECTED_KEY_ORDER, List.copyOf(SkillCatalog.ALIAS_RULES_BY_SKILL.keySet()));

        Set<String> uniqueCanonical = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        assertEquals(SkillCatalog.CANONICAL_SKILLS.size(), uniqueCanonical.size(), "Canonical skills must be unique");
    }

    @Test
    void aliasMapContentsMatchPreRefactorBaselineExactly() {
        Map<String, List<String>> expected = new LinkedHashMap<>();
        expected.put("Java", List.of("Java", "Core Java", "Java SE"));
        expected.put("Python", List.of("Python", "Python3", "Python Programming"));
        expected.put("C", List.of("C", "C Language"));
        expected.put("C++", List.of("C++", "CPP", "C Plus Plus"));
        expected.put("JavaScript", List.of("JavaScript", "JS", "ECMAScript"));
        expected.put("HTML", List.of("HTML", "HTML5"));
        expected.put("CSS", List.of("CSS", "CSS3"));
        expected.put("React", List.of("React", "ReactJS", "React.js"));
        expected.put("Node.js", List.of("Node.js", "NodeJS"));
        expected.put("FastAPI", List.of("FastAPI", "Fast API"));
        expected.put("Spring Boot", List.of("Spring Boot", "Spring", "SpringBoot"));
        expected.put("Hibernate", List.of("Hibernate", "Hibernate ORM"));
        expected.put("REST API", List.of("REST API", "REST APIs", "RESTful API", "RESTful APIs"));
        expected.put("MySQL", List.of("MySQL", "My SQL"));
        expected.put("MongoDB", List.of("MongoDB", "Mongo DB"));
        expected.put("SQL", List.of("SQL", "Structured Query Language"));
        expected.put("Git", List.of("Git", "GitHub", "Github"));
        expected.put("Docker", List.of("Docker", "Docker Container"));
        expected.put("Kubernetes", List.of("Kubernetes", "K8s"));
        expected.put("CI/CD", List.of("CI/CD", "CI CD", "Continuous Integration"));
        expected.put("AWS", List.of("AWS", "Amazon Web Services", "EC2", "S3", "Lambda"));
        expected.put("Azure", List.of("Azure", "Microsoft Azure"));
        expected.put("Cloud Computing", List.of("Cloud Computing", "Cloud Technologies", "Cloud Platforms", "Cloud Infrastructure"));
        expected.put("Cloud Architecture", List.of("Cloud Architecture", "Cloud Architect"));
        expected.put("Pandas", List.of("Pandas", "Pandas Library"));
        expected.put("Statistics", List.of("Statistics", "Statistical Analysis"));
        expected.put("Power BI", List.of("Power BI", "PowerBI"));
        expected.put("Data Visualization", List.of("Data Visualization", "Visualization"));
        expected.put("Machine Learning", List.of("Machine Learning", "ML"));
        expected.put("Deep Learning", List.of("Deep Learning", "DL"));
        expected.put("TensorFlow", List.of("TensorFlow", "Tensor Flow"));
        expected.put("PyTorch", List.of("PyTorch", "TorchVision", "TorchText"));
        expected.put("NLP", List.of("NLP", "Natural Language Processing"));
        expected.put("ETL", List.of("ETL", "Extract Transform Load"));
        expected.put("Data Warehousing", List.of("Data Warehouse", "Data Warehousing"));
        expected.put("Data Processing", List.of("Data Processing", "Data Pipeline"));
        expected.put("OOP", List.of("OOP", "Object Oriented Programming"));
        expected.put("Algorithms", List.of("Algorithms", "Algorithm Design"));
        expected.put("Data Structures", List.of("Data Structures", "DS & Algo", "DS/Algo"));
        expected.put("DSA", List.of("DSA", "Data Structures and Algorithms"));
        expected.put("Problem Solving", List.of("Problem Solving", "Analytical Thinking"));
        expected.put("Manual Testing", List.of("Manual Testing", "Software Testing"));
        expected.put("Selenium", List.of("Selenium", "Selenium WebDriver"));
        expected.put("JUnit", List.of("JUnit", "JUnit5"));
        expected.put("Bug Tracking", List.of("Bug Tracking", "Bug Fixing"));
        expected.put("Swift", List.of("Swift", "Swift Language", "Swift Programming"));
        expected.put("SwiftUI", List.of("SwiftUI"));
        expected.put("UIKit", List.of("UIKit"));
        expected.put("Objective-C", List.of("Objective-C", "Objective C"));
        expected.put("Xcode", List.of("Xcode"));
        expected.put("iOS Development", List.of("iOS Development", "iOS"));
        expected.put("Embedded C", List.of("Embedded C", "Embedded-C"));
        expected.put("Microcontrollers", List.of("Microcontroller", "Microcontrollers", "Arduino", "ESP32", "ESP8266", "STM32", "8051", "PIC"));
        expected.put("RTOS", List.of("RTOS", "FreeRTOS", "Real Time Operating System"));
        expected.put("Debugging", List.of("Debugging", "Debug"));
        expected.put("Responsive Design", List.of("Responsive Design", "Responsive UI"));
        expected.put("Communication", List.of("Communication", "Communication Skills"));
        expected.put("Requirement Analysis", List.of("Requirement Analysis", "Requirements Gathering"));
        expected.put("Documentation", List.of("Documentation", "Technical Documentation"));
        expected.put("Cyber Security", List.of("Cyber Security", "Cybersecurity"));
        expected.put("SIEM", List.of("SIEM", "Security Information and Event Management"));
        expected.put("Risk Assessment", List.of("Risk Assessment", "Risk Analysis"));
        expected.put("Spark", List.of("Spark", "Apache Spark"));
        expected.put("Bootstrap", List.of("Bootstrap", "Bootstrap Framework"));
        expected.put("System Design", List.of("System Design", "Software Architecture"));
        expected.put("PostgreSQL", List.of("PostgreSQL", "Postgres", "Postgre SQL", "PostgreSQL database"));
        expected.put("TypeScript", List.of("TypeScript", "Type Script"));
        expected.put("Next.js", List.of("Next.js", "NextJS", "Next JS"));
        expected.put("Vue.js", List.of("Vue.js", "VueJS", "Vue JS", "Vue"));
        expected.put("Express.js", List.of("Express.js", "ExpressJS", "Express JS"));
        expected.put("GCP", List.of("GCP", "Google Cloud Platform", "Google Cloud"));
        expected.put("Scikit-learn", List.of("Scikit-learn", "scikit learn", "sklearn"));

        assertEquals(expected, SkillCatalog.SKILL_ALIASES);
        for (Map.Entry<String, List<String>> entry : expected.entrySet()) {
            assertEquals(entry.getValue(), SkillCatalog.getAliasesForSkill(entry.getKey()));
        }
        assertEquals(List.of("Microservices"), SkillCatalog.getAliasesForSkill("Microservices"));
        assertEquals(List.of("Linux"), SkillCatalog.getAliasesForSkill("Linux"));
        assertEquals(List.of("Networking"), SkillCatalog.getAliasesForSkill("Networking"));
        assertEquals(List.of("Excel"), SkillCatalog.getAliasesForSkill("Excel"));
        assertEquals(List.of("UnknownSkill"), SkillCatalog.getAliasesForSkill("UnknownSkill"));
    }

    @Test
    void everyRuleIsValidAndNoCrossSkillAliasCollisionExists() {
        Set<String> canonicalSet = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        Set<String> exactRuleKeys = new HashSet<>();
        Map<String, String> aliasOwner = new HashMap<>();

        for (SkillAliasRule rule : SkillCatalog.ALIAS_RULES) {
            assertTrue(canonicalSet.contains(rule.canonicalSkill()),
                    "Rule references unknown canonical skill: " + rule.canonicalSkill());
            assertNotNull(rule.matchType());
            assertNotNull(rule.scope());
            assertTrue(exactRuleKeys.add(rule.canonicalSkill() + "::" + rule.alias()),
                    "Duplicate exact rule entry: " + rule.canonicalSkill() + "::" + rule.alias());

            String normAlias = rule.alias().trim().toLowerCase(Locale.ROOT);
            String existingOwner = aliasOwner.putIfAbsent(normAlias, rule.canonicalSkill());
            if (existingOwner != null) {
                assertEquals(existingOwner, rule.canonicalSkill(),
                        "Alias '" + rule.alias() + "' collides across canonical skills: "
                                + existingOwner + " vs " + rule.canonicalSkill());
            }
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void exclusionGroupsDoNotCollideWithCatalogAliases() {
        for (DistinctTechnologyGroup group : SkillExclusionRegistry.DISTINCT_TECHNOLOGY_GROUPS) {
            Map<String, String> tokenOwner = new HashMap<>();
            for (String member : group.distinctSkills()) {
                String normMember = member.trim().toLowerCase(Locale.ROOT);
                String prev = tokenOwner.putIfAbsent(normMember, member);
                if (prev != null) {
                    assertEquals(prev, member, "Distinct-technology collision in " + group.groupId());
                }
                for (SkillAliasRule rule : SkillCatalog.getAliasRulesForSkill(member)) {
                    String normAlias = rule.alias().trim().toLowerCase(Locale.ROOT);
                    String aliasPrev = tokenOwner.putIfAbsent(normAlias, member);
                    if (aliasPrev != null) {
                        assertEquals(aliasPrev, member,
                                "Alias '" + rule.alias() + "' collides inside group " + group.groupId());
                    }
                }
            }
        }

        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("Java", "JavaScript"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies(" java ", "javascript"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("C", "C++"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("AWS", "Azure"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("MySQL", "MongoDB"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("React", "Angular"));
        assertFalse(SkillExclusionRegistry.areDistinctTechnologies("Java", "Java"));
        assertFalse(SkillExclusionRegistry.areDistinctTechnologies("Java", "Spring Boot"));
        assertFalse(SkillExclusionRegistry.areDistinctTechnologies("AWS", null));

        // Backward-compatible deprecated delegating APIs stay consistent
        assertEquals(
                SkillExclusionRegistry.DISTINCT_TECHNOLOGY_GROUPS.size(),
                SkillExclusionRegistry.EXCLUSION_GROUPS.size()
        );
        assertEquals(
                SkillExclusionRegistry.areDistinctTechnologies("Java", "JavaScript"),
                SkillExclusionRegistry.areMutuallyExclusive("Java", "JavaScript")
        );
    }

    @Test
    void guardedAndLegacyBroadAliasesAreProperlyTaggedAndPreserved() {
        Set<String> guardedAliases = Set.of("C", "Spring", "Swift", "Communication", "ML", "DL", "DS & Algo", "DS/Algo");
        for (String alias : guardedAliases) {
            SkillAliasRule rule = SkillCatalog.ALIAS_RULES.stream()
                    .filter(r -> r.alias().equals(alias))
                    .findFirst()
                    .orElseThrow();
            assertNotNull(rule.guardRuleId(), "Expected guardRuleId on " + alias);
            assertFalse(rule.guardRuleId().isBlank(), "Expected non-blank guardRuleId on " + alias);
        }

        List<SkillAliasRule> ambiguous = SkillCatalog.getAliasRulesByType(AliasMatchType.AMBIGUOUS_CONSERVATIVE);
        Set<String> ambiguousAliases = new HashSet<>();
        for (SkillAliasRule rule : ambiguous) {
            ambiguousAliases.add(rule.alias());
        }
        assertTrue(ambiguousAliases.contains("Spring"));
        assertTrue(ambiguousAliases.contains("Software Testing"));
        assertTrue(ambiguousAliases.contains("GitHub"));
        assertTrue(ambiguousAliases.contains("iOS"));
        assertTrue(ambiguousAliases.contains("Visualization"));

        // Verify legacy broad aliases were NOT tightened or removed in Phase 3.4a
        assertTrue(SkillCatalog.getAliasesForSkill("Spring Boot").contains("Spring"));
        assertTrue(SkillCatalog.getAliasesForSkill("Manual Testing").contains("Software Testing"));
        assertTrue(SkillCatalog.getAliasesForSkill("Git").contains("GitHub"));
        assertTrue(SkillCatalog.getAliasesForSkill("iOS Development").contains("iOS"));
        assertTrue(SkillCatalog.getAliasesForSkill("Data Visualization").contains("Visualization"));
    }

    @Test
    @SuppressWarnings("deprecation")
    void collectionsAreUnmodifiableAndRoleCatalogMatchesCanonicalSkills() {
        assertThrows(UnsupportedOperationException.class, () -> SkillCatalog.CANONICAL_SKILLS.add("X"));
        assertThrows(UnsupportedOperationException.class, () -> SkillCatalog.SKILL_ALIASES.put("X", List.of("X")));
        assertThrows(UnsupportedOperationException.class, () -> SkillCatalog.ALIAS_RULES.clear());
        assertThrows(UnsupportedOperationException.class, () -> SkillCatalog.ALIAS_RULES_BY_SKILL.clear());
        assertThrows(UnsupportedOperationException.class, () -> SkillExclusionRegistry.DISTINCT_TECHNOLOGY_GROUPS.clear());
        assertThrows(UnsupportedOperationException.class, () -> SkillExclusionRegistry.EXCLUSION_GROUPS.clear());

        assertEquals(18, RoleCatalog.ROLE_SKILLS.size(), "18-role catalog must remain unchanged");
        Set<String> canonicalSet = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        for (Map.Entry<String, List<String>> role : RoleCatalog.ROLE_SKILLS.entrySet()) {
            for (String required : role.getValue()) {
                assertTrue(canonicalSet.contains(required),
                        "Role '" + role.getKey() + "' references unknown canonical skill: " + required);
            }
        }
    }

    @Test
    @SuppressWarnings("deprecation")
    void recordValidationRejectsInvalidArguments() {
        assertThrows(IllegalArgumentException.class,
                () -> new SkillAliasRule(" ", "Java", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null));
        assertThrows(IllegalArgumentException.class,
                () -> new SkillAliasRule("Java", "", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null));
        assertThrows(NullPointerException.class,
                () -> new SkillAliasRule("Java", "Java", null, AliasScope.BOTH_JD_AND_RESUME, false, null, null));
        assertThrows(NullPointerException.class,
                () -> new SkillAliasRule("Java", "Java", AliasMatchType.EXACT, null, false, null, null));

        assertThrows(IllegalArgumentException.class,
                () -> new DistinctTechnologyGroup(" ", "Domain", List.of("A", "B"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new DistinctTechnologyGroup("G1", "Domain", List.of("A"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new DistinctTechnologyGroup("G1", "Domain", List.of("Java", "java"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new DistinctTechnologyGroup("G1", "Domain", List.of("A", "B"), " "));

        assertThrows(IllegalArgumentException.class,
                () -> new ExclusionGroup(" ", "Domain", List.of("A", "B"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new ExclusionGroup("G1", "Domain", List.of("A"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new ExclusionGroup("G1", "Domain", List.of("Java", "java"), "Reason"));
        assertThrows(IllegalArgumentException.class,
                () -> new ExclusionGroup("G1", "Domain", List.of("A", "B"), " "));
    }
}
