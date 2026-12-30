package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.catalog.SkillExclusionRegistry;
import com.resumeanalyzer.dto.RoleMatchDto;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase36CatalogExpansionTest {

    private SkillEngineService skillEngineService;
    private RoleMatchingService roleMatchingService;

    @BeforeEach
    void setUp() {
        skillEngineService = new SkillEngineService();
        roleMatchingService = new RoleMatchingService(skillEngineService, new AtsScoringService());
    }

    private void assertParity(String resumeText) {
        List<String> detected = skillEngineService.detectResumeSkills(resumeText);
        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resumeText);
        assertEquals(detected, ledger.getQualifyingSkills(),
                "detectResumeSkills() and extractEvidence().getQualifyingSkills() must match for:\n" + resumeText);
    }

    @Test
    @DisplayName("1. All 7 new canonical skills and every approved alias are recognized")
    void testNewCanonicalSkillsAndAliases() {
        // PostgreSQL
        for (String token : List.of("PostgreSQL", "Postgres", "Postgre SQL", "PostgreSQL database")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("PostgreSQL"), "Expected PostgreSQL for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // TypeScript
        for (String token : List.of("TypeScript", "Type Script")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("TypeScript"), "Expected TypeScript for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // Next.js
        for (String token : List.of("Next.js", "NextJS", "Next JS")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("Next.js"), "Expected Next.js for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // Vue.js
        for (String token : List.of("Vue.js", "VueJS", "Vue JS", "Vue")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("Vue.js"), "Expected Vue.js for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // Express.js
        for (String token : List.of("Express.js", "ExpressJS", "Express JS")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("Express.js"), "Expected Express.js for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // GCP
        for (String token : List.of("GCP", "Google Cloud Platform", "Google Cloud")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("GCP"), "Expected GCP for alias: " + token + " -> " + skills);
            assertParity(text);
        }

        // Scikit-learn
        for (String token : List.of("Scikit-learn", "scikit-learn", "scikit learn", "sklearn")) {
            String text = "SKILLS\n" + token;
            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("Scikit-learn"), "Expected Scikit-learn for alias: " + token + " -> " + skills);
            assertParity(text);
        }
    }

    @Test
    @DisplayName("2. Distinct-technology and false-positive safeguards prevent cross-matching")
    void testDistinctTechnologyAndProseSafeguards() {
        // JavaScript != TypeScript
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJavaScript"));
        assertEquals(List.of("TypeScript"), skillEngineService.detectResumeSkills("SKILLS\nTypeScript"));

        // React / Next.js != Vue.js
        assertFalse(skillEngineService.detectResumeSkills("SKILLS\nReact, Next.js").contains("Vue.js"));
        assertFalse(skillEngineService.detectResumeSkills("SKILLS\nVue.js").contains("React"));
        assertFalse(skillEngineService.detectResumeSkills("SKILLS\nVue.js").contains("Next.js"));

        // Dotted and space-separated .js frameworks must NOT produce bare JavaScript
        for (String fw : List.of(
                "Node.js developer", "Next.js developer", "Vue.js developer", "Express.js developer",
                "Next JS", "Vue JS", "Express JS"
        )) {
            String text = "SKILLS\n" + fw;
            assertFalse(skillEngineService.detectResumeSkills(text).contains("JavaScript"),
                    "Framework alone must not imply JavaScript: " + fw);
        }

        // Ordinary English "express" must NOT match Express.js
        for (String sample : List.of(
                "SUMMARY\nI would like to express gratitude to my mentors.",
                "EXPERIENCE\nManaged express delivery logistics for regional orders.",
                "EXPERIENCE\nWorked on billing integrations with American Express."
        )) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Express.js"),
                    "Ordinary English 'express' must not match Express.js: " + sample);
            assertParity(sample);
        }
        assertFalse(SkillCatalog.getAliasesForSkill("Express.js").contains("Express"));

        // Non-technical "vue" / French phrases / venue names must NOT match Vue.js
        for (String sample : List.of(
                "SUMMARY\nExperienced deja vue in legacy redesigns.",
                "EXPERIENCE\nCoordinated event screening at Vue cinema.",
                "EXPERIENCE\nBuilt booking portal for Vue Hotel guests.",
                "SUMMARY\nFrom a point de Vue business perspective, focused on growth."
        )) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Vue.js"),
                    "Non-tech Vue phrase must not match Vue.js: " + sample);
            assertParity(sample);
        }

        // GCP / Google Cloud must NOT trigger AWS or Azure
        List<String> gcpOnly = skillEngineService.detectResumeSkills("SKILLS\nGoogle Cloud Platform, Google Cloud");
        assertEquals(List.of("GCP"), gcpOnly);

        // Scikit-learn / sklearn must NOT imply generic Machine Learning
        assertEquals(List.of("Scikit-learn"), skillEngineService.detectResumeSkills("SKILLS\nScikit-learn"));
        assertEquals(List.of("Scikit-learn"), skillEngineService.detectResumeSkills("SKILLS\nsklearn"));

        // PostgreSQL / Postgres / Postgre SQL (single, double, multiple spaces, tab) / PostgreSQL database must NOT imply generic SQL
        for (String pgVariant : List.of(
                "PostgreSQL",
                "PostgreSQL database",
                "Postgres",
                "Postgre SQL",
                "Postgre  SQL",
                "Postgre    SQL",
                "Postgre\tSQL"
        )) {
            String text = "SKILLS\n" + pgVariant;
            List<String> detected = skillEngineService.detectResumeSkills(text);
            assertFalse(detected.contains("SQL"),
                    "PostgreSQL variant must NOT produce generic SQL: '" + pgVariant + "' -> " + detected);
            assertParity(text);
        }

        // Single-space alias and canonical variants still map to PostgreSQL
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgreSQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgreSQL database"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgres"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgre SQL"));

        // Explicit SQL alongside PostgreSQL (including multi-space Postgre  SQL) still matches SQL
        assertEquals(List.of("PostgreSQL", "SQL"),
                skillEngineService.detectResumeSkills("SKILLS\nPostgreSQL, SQL"));
        assertEquals(List.of("PostgreSQL", "SQL"),
                skillEngineService.detectResumeSkills("SKILLS\nPostgre SQL, SQL"));
        assertEquals(List.of("PostgreSQL", "SQL"),
                skillEngineService.detectResumeSkills("SKILLS\nPostgre  SQL, SQL"));
        assertEquals(List.of("PostgreSQL", "SQL"),
                skillEngineService.detectResumeSkills("SKILLS\nPostgre    SQL and SQL"));
        assertParity("SKILLS\nPostgre  SQL, SQL");

        // Job description also avoids false generic SQL on PostgreSQL / Postgre SQL spacing variants
        for (String jdPg : List.of(
                "Required: PostgreSQL",
                "Required: PostgreSQL database",
                "Required: Postgre SQL",
                "Required: Postgre  SQL",
                "Required: Postgre    SQL"
        )) {
            assertFalse(skillEngineService.detectJobSkills(jdPg).contains("SQL"),
                    "JD PostgreSQL variant must NOT produce generic SQL: " + jdPg);
        }
        assertEquals(List.of("SQL", "PostgreSQL"),
                skillEngineService.detectJobSkills("Required: PostgreSQL, SQL"));

        // Preserve Java / JavaScript and C / C++ safeguards
        assertEquals(List.of("Java"), skillEngineService.detectResumeSkills("SKILLS\nJava"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJavaScript"));
        assertEquals(List.of("C"), skillEngineService.detectResumeSkills("SKILLS\nC"));
        assertEquals(List.of("C++"), skillEngineService.detectResumeSkills("SKILLS\nC++"));
    }

    @Test
    @DisplayName("3. All 7 coexistence pairs are simultaneously detected when both skills are present")
    void testAllSevenCoexistencePairs() {
        assertEquals(List.of("MySQL", "PostgreSQL"),
                skillEngineService.detectResumeSkills("SKILLS\nPostgreSQL, MySQL"));
        assertEquals(List.of("JavaScript", "TypeScript"),
                skillEngineService.detectResumeSkills("SKILLS\nJavaScript, TypeScript"));
        assertEquals(List.of("Next.js", "React"),
                skillEngineService.detectResumeSkills("SKILLS\nReact, Next.js"));
        assertEquals(List.of("React", "Vue.js"),
                skillEngineService.detectResumeSkills("SKILLS\nVue.js, React"));
        assertEquals(List.of("Express.js", "Node.js"),
                skillEngineService.detectResumeSkills("SKILLS\nExpress.js, Node.js"));
        assertEquals(List.of("AWS", "GCP"),
                skillEngineService.detectResumeSkills("SKILLS\nGCP, AWS"));
        assertEquals(List.of("Scikit-learn", "TensorFlow"),
                skillEngineService.detectResumeSkills("SKILLS\nScikit-learn, TensorFlow"));

        // Existing distinct-technology registry entries still mark distinctness without suppressing coexistence
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("PostgreSQL", "MySQL"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("GCP", "AWS"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("Vue.js", "React"));
    }

    @Test
    @DisplayName("4. Dotted frameworks are preserved inside PROJECTS action clauses and JD remains canonical-only")
    void testDottedFrameworksInProjectsAndJobCanonicalOnly() {
        String resume = "PROJECTS\nBuilt a dashboard using Next.js, Vue.js, and Express.js backed by PostgreSQL.";
        List<String> detected = skillEngineService.detectResumeSkills(resume);
        assertTrue(detected.containsAll(List.of("Next.js", "Vue.js", "Express.js", "PostgreSQL")),
                "Expected dotted technologies and PostgreSQL in project clause: " + detected);
        assertFalse(detected.contains("JavaScript"), "Dotted frameworks must not imply bare JavaScript");
        assertParity(resume);

        // Next.js and Next JS in an unstructured comma-separated skill list must NOT be dropped as prose stopword "next"
        String unstructured = "React, TypeScript, Next.js, Vue.js, Express.js, PostgreSQL";
        List<String> unstructuredSkills = skillEngineService.detectResumeSkills(unstructured);
        assertEquals(
                List.of("Express.js", "Next.js", "PostgreSQL", "React", "TypeScript", "Vue.js"),
                unstructuredSkills
        );
        assertParity(unstructured);

        String unstructuredNextSpace = "React, Next JS, TypeScript";
        assertEquals(List.of("Next.js", "React", "TypeScript"), skillEngineService.detectResumeSkills(unstructuredNextSpace));
        assertParity(unstructuredNextSpace);

        // Ordinary prose with "next" remains excluded
        assertTrue(skillEngineService.detectResumeSkills("Next role involving Python and AWS.").isEmpty());

        // Phase 3.7: JD normalizes BOTH_JD_AND_RESUME aliases to canonical names; RESUME_ONLY 'Vue' remains excluded
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Required: Postgres"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Required: Postgre SQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Required: PostgreSQL database"));
        assertEquals(List.of("TypeScript"), skillEngineService.detectJobSkills("Required: Type Script"));
        assertEquals(List.of("Next.js"), skillEngineService.detectJobSkills("Required: NextJS"));
        assertEquals(List.of("Next.js"), skillEngineService.detectJobSkills("Required: Next JS"));
        assertEquals(List.of("Vue.js"), skillEngineService.detectJobSkills("Required: VueJS"));
        assertEquals(List.of("Vue.js"), skillEngineService.detectJobSkills("Required: Vue JS"));
        assertTrue(skillEngineService.detectJobSkills("Required: Vue").isEmpty(),
                "RESUME_ONLY alias 'Vue' must remain excluded from JD matching");
        assertEquals(List.of("Express.js"), skillEngineService.detectJobSkills("Required: ExpressJS"));
        assertEquals(List.of("Express.js"), skillEngineService.detectJobSkills("Required: Express JS"));
        assertEquals(List.of("GCP"), skillEngineService.detectJobSkills("Required: Google Cloud Platform"));
        assertEquals(List.of("GCP"), skillEngineService.detectJobSkills("Required: Google Cloud"));
        assertEquals(List.of("Scikit-learn"), skillEngineService.detectJobSkills("Required: scikit learn"));
        assertEquals(List.of("Scikit-learn"), skillEngineService.detectJobSkills("Required: sklearn"));

        // Case-insensitive canonical JD matching works for all 7 new skills
        String jdCanonical = "Required: postgresql, typescript, next.js, vue.js, express.js, gcp, scikit-learn.";
        List<String> jdDetected = skillEngineService.detectJobSkills(jdCanonical);
        assertEquals(7, jdDetected.size());
        assertTrue(jdDetected.containsAll(List.of(
                "PostgreSQL", "TypeScript", "Next.js", "Vue.js", "Express.js", "GCP", "Scikit-learn"
        )));
    }

    @Test
    @DisplayName("5. Exactly 18 roles remain and updated roles report exact denominators and scores")
    void testUpdatedRoleCatalogRequirementsAndMatching() {
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        // Backend Developer: denominator 10 (added Express.js, PostgreSQL)
        List<String> backendReq = RoleCatalog.ROLE_SKILLS.get("Backend Developer");
        assertEquals(10, backendReq.size());
        assertTrue(backendReq.containsAll(List.of("Express.js", "PostgreSQL")));
        List<String> backendCandidate = List.of("Java", "Spring Boot", "FastAPI", "REST API", "SQL", "MySQL", "Docker", "Git");
        RoleMatchDto backendWithoutNew = findRoleMatch(backendCandidate, "Backend Developer");
        assertEquals(80.0, backendWithoutNew.getMatchScore(), 0.0001);
        assertEquals(8, skillEngineService.calculateMatchedSkills(backendReq, backendCandidate).size());
        assertEquals(List.of("Express.js", "PostgreSQL"), skillEngineService.calculateMissingSkills(backendReq, backendCandidate));
        RoleMatchDto backendOneNew = findRoleMatch(
                List.of("Java", "Spring Boot", "FastAPI", "REST API", "SQL", "MySQL", "PostgreSQL", "Docker", "Git"),
                "Backend Developer"
        );
        assertEquals(90.0, backendOneNew.getMatchScore(), 0.0001);
        RoleMatchDto backendFull = findRoleMatch(backendReq, "Backend Developer");
        assertEquals(100.0, backendFull.getMatchScore(), 0.0001);

        // Frontend Developer: denominator 8 (added TypeScript)
        List<String> frontendReq = RoleCatalog.ROLE_SKILLS.get("Frontend Developer");
        assertEquals(8, frontendReq.size());
        assertTrue(frontendReq.contains("TypeScript"));
        List<String> frontendCandidate = List.of("HTML", "CSS", "JavaScript", "React", "Bootstrap", "Responsive Design", "Git");
        RoleMatchDto frontendWithoutNew = findRoleMatch(frontendCandidate, "Frontend Developer");
        assertEquals(87.5, frontendWithoutNew.getMatchScore(), 0.0001);
        assertEquals(7, skillEngineService.calculateMatchedSkills(frontendReq, frontendCandidate).size());
        assertEquals(List.of("TypeScript"), skillEngineService.calculateMissingSkills(frontendReq, frontendCandidate));
        RoleMatchDto frontendFull = findRoleMatch(frontendReq, "Frontend Developer");
        assertEquals(100.0, frontendFull.getMatchScore(), 0.0001);

        // Full Stack Developer: denominator 10 (added TypeScript, PostgreSQL)
        List<String> fullStackReq = RoleCatalog.ROLE_SKILLS.get("Full Stack Developer");
        assertEquals(10, fullStackReq.size());
        assertTrue(fullStackReq.containsAll(List.of("TypeScript", "PostgreSQL")));
        List<String> fullStackCandidate = List.of("HTML", "CSS", "JavaScript", "React", "FastAPI", "SQL", "Git", "Docker");
        RoleMatchDto fullStackWithoutNew = findRoleMatch(fullStackCandidate, "Full Stack Developer");
        assertEquals(80.0, fullStackWithoutNew.getMatchScore(), 0.0001);
        assertEquals(8, skillEngineService.calculateMatchedSkills(fullStackReq, fullStackCandidate).size());
        assertEquals(List.of("TypeScript", "PostgreSQL"), skillEngineService.calculateMissingSkills(fullStackReq, fullStackCandidate));
        RoleMatchDto fullStackFull = findRoleMatch(fullStackReq, "Full Stack Developer");
        assertEquals(100.0, fullStackFull.getMatchScore(), 0.0001);

        // Cloud Engineer: denominator 7 (added GCP)
        List<String> cloudReq = RoleCatalog.ROLE_SKILLS.get("Cloud Engineer");
        assertEquals(7, cloudReq.size());
        assertTrue(cloudReq.contains("GCP"));
        List<String> cloudCandidate = List.of("AWS", "Azure", "Docker", "Kubernetes", "Linux", "Cloud Computing");
        RoleMatchDto cloudWithoutNew = findRoleMatch(cloudCandidate, "Cloud Engineer");
        assertEquals(85.71, cloudWithoutNew.getMatchScore(), 0.0001);
        assertEquals(6, skillEngineService.calculateMatchedSkills(cloudReq, cloudCandidate).size());
        assertEquals(List.of("GCP"), skillEngineService.calculateMissingSkills(cloudReq, cloudCandidate));
        RoleMatchDto cloudFull = findRoleMatch(cloudReq, "Cloud Engineer");
        assertEquals(100.0, cloudFull.getMatchScore(), 0.0001);

        // Machine Learning Engineer: denominator 7 (added Scikit-learn)
        List<String> mlReq = RoleCatalog.ROLE_SKILLS.get("Machine Learning Engineer");
        assertEquals(7, mlReq.size());
        assertTrue(mlReq.contains("Scikit-learn"));
        List<String> mlCandidate = List.of("Python", "Machine Learning", "TensorFlow", "PyTorch", "Pandas", "Statistics");
        RoleMatchDto mlWithoutNew = findRoleMatch(mlCandidate, "Machine Learning Engineer");
        assertEquals(85.71, mlWithoutNew.getMatchScore(), 0.0001);
        assertEquals(6, skillEngineService.calculateMatchedSkills(mlReq, mlCandidate).size());
        assertEquals(List.of("Scikit-learn"), skillEngineService.calculateMissingSkills(mlReq, mlCandidate));
        RoleMatchDto mlFull = findRoleMatch(mlReq, "Machine Learning Engineer");
        assertEquals(100.0, mlFull.getMatchScore(), 0.0001);

        // Next.js and Vue.js are intentionally not added to RoleCatalog to avoid penalizing React-only candidates
        assertFalse(frontendReq.contains("Next.js"));
        assertFalse(frontendReq.contains("Vue.js"));
        assertFalse(fullStackReq.contains("Next.js"));
        assertFalse(fullStackReq.contains("Vue.js"));
    }

    private RoleMatchDto findRoleMatch(List<String> skills, String roleName) {
        return roleMatchingService.matchRoles(skills, 18).stream()
                .filter(r -> roleName.equals(r.getRole()))
                .findFirst()
                .orElseThrow();
    }
}
