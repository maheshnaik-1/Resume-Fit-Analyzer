package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.RoleMatchDto;
import com.resumeanalyzer.dto.SkillAnalysisResultDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase37JobDescriptionIntelligenceTest {

    private SkillEngineService skillEngineService;
    private AtsScoringService atsScoringService;
    private RoleMatchingService roleMatchingService;

    @BeforeEach
    void setUp() {
        skillEngineService = new SkillEngineService();
        atsScoringService = new AtsScoringService();
        roleMatchingService = new RoleMatchingService(skillEngineService, atsScoringService);
    }

    @Test
    @DisplayName("1. Supported BOTH_JD_AND_RESUME aliases normalize to canonical names in job descriptions")
    void testJobDescriptionAliasNormalization() {
        Map<String, String> aliasToCanonical = Map.ofEntries(
                Map.entry("Postgres", "PostgreSQL"),
                Map.entry("Postgre SQL", "PostgreSQL"),
                Map.entry("PostgreSQL database", "PostgreSQL"),
                Map.entry("Type Script", "TypeScript"),
                Map.entry("NextJS", "Next.js"),
                Map.entry("Next JS", "Next.js"),
                Map.entry("VueJS", "Vue.js"),
                Map.entry("Vue JS", "Vue.js"),
                Map.entry("ExpressJS", "Express.js"),
                Map.entry("Express JS", "Express.js"),
                Map.entry("Google Cloud Platform", "GCP"),
                Map.entry("Google Cloud", "GCP"),
                Map.entry("scikit learn", "Scikit-learn"),
                Map.entry("sklearn", "Scikit-learn"),
                Map.entry("Core Java", "Java"),
                Map.entry("Java SE", "Java"),
                Map.entry("Python3", "Python"),
                Map.entry("Python Programming", "Python"),
                Map.entry("C Language", "C"),
                Map.entry("CPP", "C++"),
                Map.entry("C Plus Plus", "C++"),
                Map.entry("JS", "JavaScript"),
                Map.entry("ECMAScript", "JavaScript"),
                Map.entry("ReactJS", "React"),
                Map.entry("React.js", "React"),
                Map.entry("NodeJS", "Node.js"),
                Map.entry("Fast API", "FastAPI"),
                Map.entry("SpringBoot", "Spring Boot"),
                Map.entry("Hibernate ORM", "Hibernate"),
                Map.entry("K8s", "Kubernetes"),
                Map.entry("Amazon Web Services", "AWS"),
                Map.entry("Microsoft Azure", "Azure"),
                Map.entry("Apache Spark", "Spark"),
                Map.entry("PowerBI", "Power BI"),
                Map.entry("JUnit5", "JUnit"),
                Map.entry("Structured Query Language", "SQL")
        );

        for (Map.Entry<String, String> entry : aliasToCanonical.entrySet()) {
            String jd = "Required experience: " + entry.getKey() + ".";
            List<String> detected = skillEngineService.detectJobSkills(jd);
            assertEquals(List.of(entry.getValue()), detected,
                    "Expected alias '" + entry.getKey() + "' to normalize to '" + entry.getValue() + "', got: " + detected);
        }
    }

    @Test
    @DisplayName("2. RESUME_ONLY aliases remain excluded from job description matching")
    void testResumeOnlyAliasesStayExcludedFromJobDescriptions() {
        for (String resumeOnly : List.of(
                "Vue", "Spring", "GitHub", "Github", "Software Testing", "Bug Fixing",
                "iOS", "PIC", "8051", "Lambda", "S3", "EC2", "ML", "DL",
                "Visualization", "Data Pipeline", "Continuous Integration",
                "TorchVision", "TorchText", "Arduino", "FreeRTOS", "Debug"
        )) {
            String jd = "Required: " + resumeOnly;
            assertTrue(skillEngineService.detectJobSkills(jd).isEmpty(),
                    "RESUME_ONLY alias '" + resumeOnly + "' must NOT match in job descriptions: "
                            + skillEngineService.detectJobSkills(jd));
        }
    }

    @Test
    @DisplayName("3. Distinct technology safeguards hold across all 8 required pairs in job descriptions")
    void testDistinctTechnologySafeguardsInJobDescriptions() {
        // Java vs JavaScript
        assertEquals(List.of("Java"), skillEngineService.detectJobSkills("Required: Core Java, Java SE"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectJobSkills("Required: JavaScript, JS, ECMAScript"));
        assertEquals(List.of("Java", "JavaScript"), skillEngineService.detectJobSkills("Required: Core Java and ECMAScript"));

        // JavaScript vs TypeScript
        assertEquals(List.of("JavaScript"), skillEngineService.detectJobSkills("Required: JS"));
        assertEquals(List.of("TypeScript"), skillEngineService.detectJobSkills("Required: Type Script"));
        assertEquals(List.of("JavaScript", "TypeScript"), skillEngineService.detectJobSkills("Required: JS and Type Script"));

        // C vs C++
        assertEquals(List.of("C"), skillEngineService.detectJobSkills("Required: C Language"));
        assertEquals(List.of("C++"), skillEngineService.detectJobSkills("Required: CPP, C Plus Plus"));
        assertEquals(List.of("C", "C++"), skillEngineService.detectJobSkills("Required: C Language and CPP"));

        // React vs Vue.js
        assertEquals(List.of("React"), skillEngineService.detectJobSkills("Required: ReactJS, React.js"));
        assertEquals(List.of("Vue.js"), skillEngineService.detectJobSkills("Required: VueJS, Vue JS"));
        assertEquals(List.of("React", "Vue.js"), skillEngineService.detectJobSkills("Required: React.js and VueJS"));

        // Express.js vs ordinary English "express"
        assertTrue(skillEngineService.detectJobSkills(
                "Candidates should express ideas clearly and handle express delivery workflows."
        ).isEmpty());
        assertEquals(List.of("Express.js"), skillEngineService.detectJobSkills("Required: Express JS"));
        assertFalse(skillEngineService.detectJobSkills("Required: Express JS").contains("JavaScript"));

        // SQL vs PostgreSQL (single, double, multiple spaces, tab)
        for (String pg : List.of("PostgreSQL", "PostgreSQL database", "Postgres", "Postgre SQL", "Postgre  SQL", "Postgre    SQL", "Postgre\tSQL")) {
            assertFalse(skillEngineService.detectJobSkills("Required: " + pg).contains("SQL"),
                    "JD PostgreSQL variant must NOT produce generic SQL: " + pg);
        }
        assertEquals(List.of("SQL", "PostgreSQL"), skillEngineService.detectJobSkills("Required: Postgres and SQL"));

        // AWS vs GCP
        assertEquals(List.of("AWS"), skillEngineService.detectJobSkills("Required: Amazon Web Services"));
        assertEquals(List.of("GCP"), skillEngineService.detectJobSkills("Required: Google Cloud Platform, Google Cloud"));
        assertEquals(List.of("AWS", "GCP"), skillEngineService.detectJobSkills("Required: Amazon Web Services and Google Cloud"));

        // Generic Machine Learning vs Scikit-learn
        assertEquals(List.of("Machine Learning"), skillEngineService.detectJobSkills("Required: Machine Learning"));
        assertEquals(List.of("Scikit-learn"), skillEngineService.detectJobSkills("Required: sklearn, scikit learn"));
        assertEquals(List.of("Machine Learning", "Scikit-learn"),
                skillEngineService.detectJobSkills("Required: Machine Learning and sklearn"));
    }

    @Test
    @DisplayName("4. Duplicate alias + canonical mentions return each canonical skill once in deterministic catalog order")
    void testDeduplicationAndDeterministicOrdering() {
        assertEquals(List.of("PostgreSQL"),
                skillEngineService.detectJobSkills("Required: PostgreSQL and Postgres, PostgreSQL database, Postgre SQL."));
        assertEquals(List.of("TypeScript"),
                skillEngineService.detectJobSkills("Required: TypeScript and Type Script."));
        assertEquals(List.of("GCP"),
                skillEngineService.detectJobSkills("Required: GCP and Google Cloud Platform and Google Cloud."));

        String mixedJd = "We need sklearn, Google Cloud, Express JS, VueJS, NextJS, Type Script, Postgres, PostgreSQL, GCP, and Core Java.";
        List<String> first = skillEngineService.detectJobSkills(mixedJd);
        List<String> second = skillEngineService.detectJobSkills(mixedJd);
        assertEquals(first, second, "JD detection order must be deterministic");
        // Matches SkillCatalog.CANONICAL_SKILLS order:
        // Java, PostgreSQL, TypeScript, Next.js, Vue.js, Express.js, GCP, Scikit-learn
        assertEquals(
                List.of("Java", "PostgreSQL", "TypeScript", "Next.js", "Vue.js", "Express.js", "GCP", "Scikit-learn"),
                first
        );
    }

    @Test
    @DisplayName("5. Normalized JD skills stay compatible with the 18-role catalog, ATS Option B, ranking, and tie handling")
    void testRoleMatchingAndAtsCompatibility() {
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        // End-to-end analyze() with JD aliases and resume aliases
        String resume = "SKILLS\nJava, Type Script, NextJS, Express JS, Postgres, Google Cloud, sklearn, React, Docker, Git";
        String jd = "Seeking ReactJS, Type Script, Postgres, Express JS, Google Cloud Platform, and sklearn.";
        SkillAnalysisResultDto analysis = skillEngineService.analyze(resume, jd);

        assertEquals(List.of("React", "PostgreSQL", "TypeScript", "Express.js", "GCP", "Scikit-learn"),
                analysis.getJobSkills());
        assertEquals(analysis.getJobSkills(), analysis.getMatchedSkills());
        assertTrue(analysis.getMissingSkills().isEmpty());
        assertEquals(100.0, atsScoringService.calculateRoleMatchPercentage(
                analysis.getMatchedSkills().size(), analysis.getJobSkills().size()), 0.0001);

        // Partial match preserves jobSkills order and Option B score
        String partialResume = "SKILLS\nReact, TypeScript, PostgreSQL";
        SkillAnalysisResultDto partial = skillEngineService.analyze(partialResume, jd);
        assertEquals(List.of("React", "PostgreSQL", "TypeScript"), partial.getMatchedSkills());
        assertEquals(List.of("Express.js", "GCP", "Scikit-learn"), partial.getMissingSkills());
        assertEquals(50.0, atsScoringService.calculateRoleMatchPercentage(
                partial.getMatchedSkills().size(), partial.getJobSkills().size()), 0.0001);

        // Role ranking + equal-score tie handling (alphabetical tie-breaker)
        List<RoleMatchDto> tied = roleMatchingService.matchRoles(List.of("Docker", "Git"), 18);
        List<RoleMatchDto> zeroOrPositive = tied.stream()
                .filter(r -> r.getMatchScore() > 0)
                .toList();
        for (int i = 1; i < zeroOrPositive.size(); i++) {
            RoleMatchDto prev = zeroOrPositive.get(i - 1);
            RoleMatchDto curr = zeroOrPositive.get(i);
            assertTrue(prev.getMatchScore() >= curr.getMatchScore(), "Ranking must be descending by score");
            if (Double.compare(prev.getMatchScore(), curr.getMatchScore()) == 0) {
                assertTrue(prev.getRole().compareTo(curr.getRole()) < 0,
                        "Equal scores must break ties alphabetically: " + prev + " vs " + curr);
            }
        }
        // Verify exact tie: Backend Developer (2/10 = 20.0) vs Full Stack Developer (2/10 = 20.0)
        RoleMatchDto backend = tied.stream().filter(r -> "Backend Developer".equals(r.getRole())).findFirst().orElseThrow();
        RoleMatchDto fullStack = tied.stream().filter(r -> "Full Stack Developer".equals(r.getRole())).findFirst().orElseThrow();
        assertEquals(20.0, backend.getMatchScore(), 0.0001);
        assertEquals(20.0, fullStack.getMatchScore(), 0.0001);
        assertTrue(tied.indexOf(backend) < tied.indexOf(fullStack),
                "Backend Developer must rank before Full Stack Developer on equal 20.0% score");
    }
}
