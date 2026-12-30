package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.RoleMatchDto;
import com.resumeanalyzer.service.SkillEngineService.JobDescriptionSkills;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;
import com.resumeanalyzer.service.requirements.JobRequirementProfile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase38JdQualityReliabilityTest {

    private SkillEngineService skillEngineService;
    private AtsScoringService atsScoringService;
    private RoleMatchingService roleMatchingService;
    private AnalysisAssemblyService analysisAssemblyService;

    @BeforeEach
    void setUp() {
        ResumeSectionParserService sectionParserService = new ResumeSectionParserService();
        skillEngineService = new SkillEngineService(sectionParserService);
        atsScoringService = new AtsScoringService();
        roleMatchingService = new RoleMatchingService(skillEngineService, atsScoringService);
        analysisAssemblyService = new AnalysisAssemblyService(
                sectionParserService,
                skillEngineService,
                atsScoringService,
                roleMatchingService,
                new SuggestionService(),
                new ResumeHealthService(),
                new ResumeImprovementService()
        );
    }

    private void assertResumeParity(String resumeText) {
        List<String> detected = skillEngineService.detectResumeSkills(resumeText);
        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resumeText);
        assertEquals(detected, ledger.getQualifyingSkills(),
                "detectResumeSkills() and extractEvidence().getQualifyingSkills() must match for:\n" + resumeText);
    }

    @Test
    @DisplayName("1. Required vs preferred vs optional classification (inline and multiline) excludes non-required skills from ATS denominator")
    void testRequiredPreferredOptionalClassification() {
        String inlineJd = "Required: Java, SQL. Preferred: AWS, Docker. Optional: Kubernetes.";
        JobDescriptionSkills parsed = skillEngineService.extractJobDescriptionSkills(inlineJd);
        assertEquals(List.of("Java", "SQL"), parsed.requiredSkills());
        assertEquals(List.of("Docker", "AWS"), parsed.preferredSkills());
        assertEquals(List.of("Kubernetes"), parsed.optionalSkills());
        assertTrue(parsed.negatedSkills().isEmpty());
        assertEquals(List.of("Java", "SQL"), skillEngineService.detectJobSkills(inlineJd));

        // ATS Option B denominator must only count required skills (2/2 = 100.0%)
        AnalysisResponseDto response = analysisAssemblyService.assembleAnalysis(
                "cand.pdf",
                "SKILLS\nJava, SQL\nEDUCATION\nB.Tech",
                inlineJd,
                "Acme",
                "Backend Developer",
                0.1
        );
        assertEquals(List.of("Java", "SQL"), response.getJobSkills());
        assertEquals(List.of("Java", "SQL"), response.getMatchedSkills());
        assertTrue(response.getMissingSkills().isEmpty());
        assertEquals(100.0, response.getAtsScore(), 0.0001);

        // Multiline sections with nice-to-have / good-to-have / bonus headings
        String multilineJd = "Must-Have Skills:\n"
                + "- Java\n"
                + "- PostgreSQL\n\n"
                + "Nice to have:\n"
                + "- AWS\n"
                + "- Docker\n\n"
                + "Good to have:\n"
                + "- Redis, React\n\n"
                + "Bonus Skills:\n"
                + "- Kubernetes\n";
        JobDescriptionSkills multi = skillEngineService.extractJobDescriptionSkills(multilineJd);
        assertEquals(List.of("Java", "PostgreSQL"), multi.requiredSkills());
        assertEquals(List.of("React", "Docker", "AWS"), multi.preferredSkills());
        assertEquals(List.of("Kubernetes"), multi.optionalSkills());
        assertEquals(List.of("Java", "PostgreSQL"), skillEngineService.detectJobSkills(multilineJd));

        // Ordinary technical prose containing words like "required" or "preferred" must NOT reset section mode
        String technicalProse = "Preferred Skills:\n"
                + "Build microservices with AWS and Docker.\n"
                + "Experience optimizing queries for preferred latency targets using Kubernetes.";
        assertTrue(skillEngineService.detectJobSkills(technicalProse).isEmpty());
    }

    @Test
    @DisplayName("2. Negated requirements are excluded without suppressing positive requirements in the same paragraph")
    void testNegatedRequirementsAndPositiveCoexistence() {
        String jd1 = "No prior AWS experience required. Java and SQL are required.";
        assertEquals(List.of("Java", "SQL"), skillEngineService.detectJobSkills(jd1));
        assertEquals(List.of("AWS"), skillEngineService.extractJobDescriptionSkills(jd1).negatedSkills());

        String jd2 = "Docker is not required for this role.";
        assertTrue(skillEngineService.detectJobSkills(jd2).isEmpty());
        assertEquals(List.of("Docker"), skillEngineService.extractJobDescriptionSkills(jd2).negatedSkills());

        String jd3 = "Not looking for MongoDB. Java and PostgreSQL are required.";
        assertEquals(List.of("Java", "PostgreSQL"), skillEngineService.detectJobSkills(jd3));
        assertEquals(List.of("MongoDB"), skillEngineService.extractJobDescriptionSkills(jd3).negatedSkills());

        // Contrast clause in the same sentence
        String jd4 = "No prior AWS experience required, but Java and PostgreSQL are required.";
        assertEquals(List.of("Java", "PostgreSQL"), skillEngineService.detectJobSkills(jd4));
        assertEquals(List.of("AWS"), skillEngineService.extractJobDescriptionSkills(jd4).negatedSkills());

        // Positively required skill wins over negated/preferred mention elsewhere
        String jd5 = "No prior Java required. Required: Java, SQL.";
        assertEquals(List.of("Java", "SQL"), skillEngineService.detectJobSkills(jd5));
        assertTrue(skillEngineService.extractJobDescriptionSkills(jd5).negatedSkills().isEmpty());
    }

    @Test
    @DisplayName("3. JavaScript false-positive guards block multi-space and hyphenated framework forms while preserving JS")
    void testJavaScriptFalsePositiveGuards() {
        for (String variant : List.of("Next  JS", "Next-JS", "Node-JS", "Vue-JS", "Express-JS", "React-JS")) {
            List<String> jdDetected = skillEngineService.detectJobSkills("Required: " + variant);
            assertFalse(jdDetected.contains("JavaScript"),
                    "JD must NOT detect JavaScript from '" + variant + "', got: " + jdDetected);

            String resume = "SKILLS\n" + variant;
            List<String> resumeDetected = skillEngineService.detectResumeSkills(resume);
            assertFalse(resumeDetected.contains("JavaScript"),
                    "Resume must NOT detect JavaScript from '" + variant + "', got: " + resumeDetected);
            assertResumeParity(resume);
        }

        // Legitimate standalone JS and JavaScript remain detected
        assertEquals(List.of("JavaScript"), skillEngineService.detectJobSkills("Required: JavaScript"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectJobSkills("Required: JS"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectJobSkills("Required: (JS), GraphQL"));
        assertEquals(List.of("JavaScript", "React"), skillEngineService.detectJobSkills("Required: React.js, JS"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJS"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJavaScript"));
    }

    @Test
    @DisplayName("4. Multi-space aliases match across horizontal whitespace without crossing newlines")
    void testMultiSpaceAliasesAndNewlineBoundary() {
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Required: Postgre  SQL"));
        assertEquals(List.of("TypeScript"), skillEngineService.detectJobSkills("Required: Type  Script"));
        assertEquals(List.of("Next.js"), skillEngineService.detectJobSkills("Required: Next  JS"));
        assertEquals(List.of("Vue.js"), skillEngineService.detectJobSkills("Required: Vue  JS"));
        assertEquals(List.of("Express.js"), skillEngineService.detectJobSkills("Required: Express  JS"));
        assertEquals(List.of("MySQL"), skillEngineService.detectJobSkills("Required: My  SQL"));
        assertEquals(List.of("MongoDB"), skillEngineService.detectJobSkills("Required: Mongo  DB"));
        assertEquals(List.of("FastAPI"), skillEngineService.detectJobSkills("Required: Fast  API"));
        assertEquals(List.of("Power BI"), skillEngineService.detectJobSkills("Required: Power  BI"));

        // Resume side matches consistently with extractEvidence parity
        for (String pair : List.of(
                "Postgre  SQL:PostgreSQL",
                "Type  Script:TypeScript",
                "Next  JS:Next.js",
                "Vue  JS:Vue.js",
                "Express  JS:Express.js",
                "My  SQL:MySQL",
                "Mongo  DB:MongoDB",
                "Fast  API:FastAPI",
                "Power  BI:Power BI"
        )) {
            String[] parts = pair.split(":");
            String resume = "SKILLS\n" + parts[0];
            assertEquals(List.of(parts[1]), skillEngineService.detectResumeSkills(resume),
                    "Resume multi-space alias failed for " + parts[0]);
            assertResumeParity(resume);
        }

        // Must NOT cross newline boundary
        assertFalse(skillEngineService.detectJobSkills("Postgre\nSQL").contains("PostgreSQL"));
        assertFalse(skillEngineService.detectJobSkills("Type\nScript").contains("TypeScript"));
        assertFalse(skillEngineService.detectJobSkills("Next\nJS").contains("Next.js"));
    }

    @Test
    @DisplayName("5. My SQL and Postgre SQL variants never also trigger generic SQL while explicit SQL still matches")
    void testMySqlAndPostgreSqlExcludeGenericSql() {
        assertEquals(List.of("MySQL"), skillEngineService.detectJobSkills("My SQL"));
        assertEquals(List.of("MySQL"), skillEngineService.detectJobSkills("My  SQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Postgre SQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectJobSkills("Postgre  SQL"));

        assertEquals(List.of("MySQL"), skillEngineService.detectResumeSkills("SKILLS\nMy SQL"));
        assertEquals(List.of("MySQL"), skillEngineService.detectResumeSkills("SKILLS\nMy  SQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgre SQL"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgre  SQL"));
        assertResumeParity("SKILLS\nMy  SQL, Postgre  SQL");

        assertEquals(List.of("MySQL", "SQL", "PostgreSQL"),
                skillEngineService.detectJobSkills("MySQL, PostgreSQL, SQL"));
        assertEquals(List.of("MySQL", "PostgreSQL", "SQL"),
                skillEngineService.detectResumeSkills("SKILLS\nMySQL, PostgreSQL, SQL"));
    }

    @Test
    @DisplayName("6. CI-CD, Node JS, C++17, C++20, Java8, and Java17 match accurately without C/C++ or Java/JS leakage")
    void testPunctuationAndVersionSuffixes() {
        assertEquals(List.of("CI/CD"), skillEngineService.detectJobSkills("Experience with CI-CD pipelines."));
        assertEquals(List.of("CI/CD"), skillEngineService.detectResumeSkills("SKILLS\nCI-CD"));

        assertEquals(List.of("Node.js"), skillEngineService.detectJobSkills("Required: Node JS"));
        assertEquals(List.of("Node.js"), skillEngineService.detectResumeSkills("SKILLS\nNode JS"));

        assertEquals(List.of("C++"), skillEngineService.detectJobSkills("Required: C++17"));
        assertEquals(List.of("C++"), skillEngineService.detectJobSkills("Required: C++20"));
        assertEquals(List.of("C++"), skillEngineService.detectResumeSkills("SKILLS\nC++17, C++20"));

        assertEquals(List.of("Java"), skillEngineService.detectJobSkills("Required: Java8"));
        assertEquals(List.of("Java"), skillEngineService.detectJobSkills("Required: Java17"));
        assertEquals(List.of("Java"), skillEngineService.detectResumeSkills("SKILLS\nJava8, Java17"));

        // Existing distinctness & boundary safeguards stay intact
        assertFalse(skillEngineService.detectJobSkills("Required: C++17, C++20").contains("C"));
        assertFalse(skillEngineService.detectJobSkills("Required: Java8, Java17").contains("JavaScript"));
        assertTrue(skillEngineService.detectJobSkills("Required: C++999").isEmpty());
        assertTrue(skillEngineService.detectJobSkills("Required: Java123").isEmpty());
        assertResumeParity("SKILLS\nCI-CD, Node JS, C++17, Java17");
    }

    @Test
    @DisplayName("7. Excel and Swift prose false positives are suppressed while legitimate technical uses match")
    void testExcelAndSwiftProseGuards() {
        assertFalse(skillEngineService.detectJobSkills("You will Excel under pressure.").contains("Excel"));
        assertFalse(skillEngineService.detectJobSkills("Ability to Excel at problem solving.").contains("Excel"));
        assertFalse(skillEngineService.detectJobSkills("A Swift response to incidents.").contains("Swift"));
        assertFalse(skillEngineService.detectJobSkills("Processed SWIFT transfers and banking compliance.").contains("Swift"));

        assertEquals(List.of("Excel"), skillEngineService.detectJobSkills("Strong excel skills required."));
        assertEquals(List.of("Swift"), skillEngineService.detectJobSkills("Experience with Swift programming."));
        assertEquals(List.of("Excel"), skillEngineService.detectResumeSkills("SKILLS\nExcel"));
        assertEquals(List.of("Excel"), skillEngineService.detectResumeSkills("PROJECTS\nAutomated reports using excel skills."));
        assertEquals(List.of("Swift"), skillEngineService.detectResumeSkills("SKILLS\nSwift"));
        assertFalse(skillEngineService.detectResumeSkills("SUMMARY\nAbility to Excel under pressure.").contains("Excel"));
        assertFalse(skillEngineService.detectResumeSkills("SUMMARY\nEnsured a Swift response to production incidents.").contains("Swift"));
        assertResumeParity("SKILLS\nExcel, Swift");
    }

    @Test
    @DisplayName("8. Blank JD falls back to RoleCatalog; non-empty unmatched JD never silently injects RoleCatalog skills")
    void testSafeRoleCatalogFallback() {
        // Blank JD preserves existing selected-role fallback
        AnalysisResponseDto blankJdResp = analysisAssemblyService.assembleAnalysis(
                "r.pdf",
                "SKILLS\nJava, Spring Boot, Git\nEDUCATION\nB.Tech",
                "",
                "Acme",
                "Java Developer",
                0.1
        );
        assertEquals(RoleCatalog.ROLE_SKILLS.get("Java Developer"), blankJdResp.getJobSkills());
        assertEquals(8, blankJdResp.getJobSkills().size());
        assertEquals(3, blankJdResp.getMatchedSkills().size());
        assertEquals(37.5, blankJdResp.getAtsScore(), 0.0001);

        // Non-empty JD with zero recognized catalog skills must NOT silently fall back to RoleCatalog
        AnalysisResponseDto unmatchedJdResp = analysisAssemblyService.assembleAnalysis(
                "r.pdf",
                "SKILLS\nJava, Spring Boot, Git\nEDUCATION\nB.Tech",
                "GraphQL Kafka Terraform",
                "Acme",
                "Backend Developer",
                0.1
        );
        assertTrue(unmatchedJdResp.getJobSkills().isEmpty(),
                "Non-empty unmatched JD must not inject RoleCatalog skills: " + unmatchedJdResp.getJobSkills());
        assertTrue(unmatchedJdResp.getMatchedSkills().isEmpty());
        assertTrue(unmatchedJdResp.getMissingSkills().isEmpty());
        assertEquals(0.0, unmatchedJdResp.getAtsScore(), 0.0001);
        assertEquals(0, unmatchedJdResp.getScoreBreakdown().getSkills());

        // Preserves catalog & role matching invariants
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        // Existing role matching remains consistent on the same resume skills
        List<RoleMatchDto> topMatches = roleMatchingService.matchRoles(
                List.of("Java", "Spring Boot", "Git"),
                3
        );
        assertEquals(3, topMatches.size());
        assertTrue(topMatches.get(0).getMatchScore() >= topMatches.get(1).getMatchScore());
    }

    @Test
    @DisplayName("9. Certification titles do not leak vendor/tech skill tokens into JD skills while standalone skills and cert extraction are preserved")
    void testCertificationTitlesDoNotLeakIntoJobSkills() {
        // Certification title alone
        assertTrue(skillEngineService.detectJobSkills("- AWS Certified Solutions Architect.").isEmpty());
        assertTrue(skillEngineService.detectJobSkills("Required: AWS Certified Solutions Architect, CKA, PMP.").isEmpty());
        assertTrue(skillEngineService.detectJobSkills("Required: Microsoft Certified: Azure Administrator Associate.").isEmpty());
        assertTrue(skillEngineService.detectJobSkills("Required: Google Cloud Professional Cloud Architect.").isEmpty());
        assertTrue(skillEngineService.extractJobDescriptionSkills("Preferred: AWS Certified Solutions Architect.").preferredSkills().isEmpty());

        // Certification title alongside actual required skills
        assertEquals(
                List.of("Java", "Spring Boot", "Docker"),
                skillEngineService.detectJobSkills("Required: Java, Spring Boot, AWS Certified Solutions Architect, Docker.")
        );
        assertEquals(
                List.of("Python", "Kubernetes"),
                skillEngineService.detectJobSkills("Required: Python, Kubernetes, AWS Certified Solutions Architect, CKA, PMP.")
        );

        // Standalone AWS requirement
        assertEquals(List.of("AWS"), skillEngineService.detectJobSkills("Required: AWS."));
        assertEquals(List.of("AWS"), skillEngineService.detectJobSkills("Hands-on AWS experience required."));
        assertEquals(List.of("Docker", "AWS"), skillEngineService.detectJobSkills("Required: AWS, Docker."));

        // AWS certification and standalone AWS requirement together
        assertEquals(
                List.of("AWS"),
                skillEngineService.detectJobSkills("Required: AWS Certified Solutions Architect, AWS.")
        );
        assertEquals(
                List.of("AWS"),
                skillEngineService.detectJobSkills("Required: AWS Certified Solutions Architect and AWS.")
        );
        assertEquals(
                List.of("AWS"),
                skillEngineService.detectJobSkills("Required: AWS Certified Solutions Architect. AWS experience required.")
        );

        // Certification extraction itself (AWS Certified Solutions Architect, CKA, PMP) remains completely intact
        JobRequirementIntelligenceService reqService = new JobRequirementIntelligenceService();
        JobRequirementProfile profile = reqService.extractRequirements("Required: AWS Certified Solutions Architect, CKA, PMP.");
        assertEquals(3, profile.certificationRequirements().size());
        assertTrue(profile.certificationRequirements().stream()
                .anyMatch(c -> c.certificationName().equalsIgnoreCase("AWS Certified Solutions Architect")));
        assertTrue(profile.certificationRequirements().stream()
                .anyMatch(c -> c.certificationName().equalsIgnoreCase("CKA")));
        assertTrue(profile.certificationRequirements().stream()
                .anyMatch(c -> c.certificationName().equalsIgnoreCase("PMP")));
    }
}
