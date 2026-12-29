package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.dto.*;
import com.resumeanalyzer.entity.ResumeHistory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import static org.junit.jupiter.api.Assertions.*;

public class AnalysisAssemblyServiceTest {

    private AnalysisAssemblyService assemblyService;
    private ResumeImprovementService improvementService;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        ResumeSectionParserService sectionParserService = new ResumeSectionParserService();
        SkillEngineService skillEngineService = new SkillEngineService();
        AtsScoringService atsScoringService = new AtsScoringService();
        RoleMatchingService roleMatchingService = new RoleMatchingService(skillEngineService, atsScoringService);
        SuggestionService suggestionService = new SuggestionService();
        ResumeHealthService resumeHealthService = new ResumeHealthService();
        improvementService = new ResumeImprovementService();

        assemblyService = new AnalysisAssemblyService(
                sectionParserService,
                skillEngineService,
                atsScoringService,
                roleMatchingService,
                suggestionService,
                resumeHealthService,
                improvementService
        );

        objectMapper = new ObjectMapper();
    }

    @Test
    @DisplayName("1. End-to-end analysis assembly with realistic resume and job description")
    void testAssembleAnalysisRealistic() {
        String resumeText = "Experienced Java Developer with strong Spring Boot, Hibernate, MySQL, SQL, REST API, Git, and OOP skills. "
                + "Education: B.Tech in Computer Science Engineering. "
                + "Certifications: AWS, Java Programming. "
                + "Completed 2 major projects involving microservices architecture.";

        String jobDescription = "We are seeking a Java Developer with experience in Java, Spring Boot, MySQL, REST API, and Docker.";

        BestResumeDto bestResume = new BestResumeDto("Google", "Java Developer", 88.5, "2026-10-01 12:00:00");
        ResumeImprovementDto improvement = new ResumeImprovementDto(
                List.of(new ResumeImprovementHistoryDto(70.0, "2026-09-20"), new ResumeImprovementHistoryDto(80.0, "2026-10-01")),
                70.0, 80.0, 10.0
        );

        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "my_resume.pdf",
                resumeText,
                jobDescription,
                "google",
                "java developer",
                0.15,
                bestResume,
                improvement
        );

        assertNotNull(response);
        assertEquals("my_resume.pdf", response.getFilename());
        assertEquals("Google", response.getCompany());
        assertEquals("java developer", response.getRole());
        assertEquals("Google", response.getTargetCompany());
        assertEquals("java developer", response.getTargetRole());
        assertEquals(0.15, response.getAnalysisTime());

        // Resume summary
        ResumeSummaryDto summary = response.getResumeSummary();
        assertNotNull(summary);
        assertTrue(summary.getEducation().stream().anyMatch(e -> e.contains("B.Tech")));
        assertTrue(summary.getCertifications().contains("AWS"));
        assertTrue(summary.getSkills().contains("Java"));

        // Job & Matched skills (4/5 matched: Java, Spring Boot, MySQL, REST API; Docker missing)
        assertEquals(5, response.getJobSkills().size());
        assertEquals(4, response.getMatchedSkills().size());
        assertEquals(List.of("Docker"), response.getMissingSkills());

        // Score Breakdown
        ScoreBreakdownDto breakdown = response.getScoreBreakdown();
        assertEquals(80, breakdown.getSkills()); // 4/5 = 80%
        assertEquals(50, breakdown.getProjects()); // detected projects list has size 1 ("3 Projects Detected") = 50%
        assertEquals(100, breakdown.getEducation()); // B.Tech = 100%
        assertEquals(75, breakdown.getCertifications()); // 2 certs = 75%

        // V2.0 Formula: ATS score = (4 / 5) * 100 = 80.0%
        assertEquals(80.0, response.getAtsScore(), 0.001);

        // Top matches & recommendations
        assertEquals(3, response.getTopMatches().size());
        assertEquals("Java Developer", response.getTopMatches().get(0).getRole());
        assertEquals(3, response.getRecommendedRoles().size());
        assertEquals("Java Developer", response.getRecommendedRoles().get(0));

        // Resume health
        assertEquals(4, response.getResumeHealth().size());
        assertEquals("🟢 Strong technical skills", response.getResumeHealth().get(0));

        // Suggestions
        assertNotNull(response.getSuggestions());
        assertFalse(response.getSuggestions().isEmpty());

        // Best resume & improvement
        assertEquals(bestResume, response.getBestResume());
        assertEquals(improvement, response.getResumeImprovement());
    }

    @Test
    @DisplayName("2. JSON serialization preserves exact 18 snake_case keys matching Python V1.0 contract")
    void testJsonSerializationParity() throws Exception {
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "test.pdf",
                "Python FastAPI developer with B.Tech and 1 project",
                "Python FastAPI",
                "amazon",
                "SDE-1",
                0.22
        );

        String json = objectMapper.writeValueAsString(response);
        JsonNode root = objectMapper.readTree(json);

        // Verify all 18 top-level keys
        assertTrue(root.has("filename"));
        assertTrue(root.has("company"));
        assertTrue(root.has("role"));
        assertTrue(root.has("target_company"));
        assertTrue(root.has("target_role"));
        assertTrue(root.has("resume_summary"));
        assertTrue(root.has("job_skills"));
        assertTrue(root.has("matched_skills"));
        assertTrue(root.has("missing_skills"));
        assertTrue(root.has("ats_score"));
        assertTrue(root.has("score_breakdown"));
        assertTrue(root.has("recommended_roles"));
        assertTrue(root.has("top_matches"));
        assertTrue(root.has("analysis_time"));
        assertTrue(root.has("resume_health"));
        assertTrue(root.has("suggestions"));
        assertTrue(root.has("best_resume"));
        assertTrue(root.has("resume_improvement"));

        // Verify nested resume_summary keys
        JsonNode resumeSummary = root.get("resume_summary");
        assertTrue(resumeSummary.has("education"));
        assertTrue(resumeSummary.has("skills"));
        assertTrue(resumeSummary.has("projects"));
        assertTrue(resumeSummary.has("certifications"));

        // Verify nested score_breakdown keys
        JsonNode scoreBreakdown = root.get("score_breakdown");
        assertTrue(scoreBreakdown.has("skills"));
        assertTrue(scoreBreakdown.has("projects"));
        assertTrue(scoreBreakdown.has("education"));
        assertTrue(scoreBreakdown.has("certifications"));
    }

    @Test
    @DisplayName("3. BestResume and ResumeImprovement calculation from entity lists")
    void testBestResumeAndImprovementCalculation() {
        ResumeHistory h1 = new ResumeHistory();
        h1.setCompany("Amazon");
        h1.setRole("SDE-1");
        h1.setAtsScore(65.0);
        h1.setAnalyzedAt("2026-09-01 10:00:00");

        ResumeHistory h2 = new ResumeHistory();
        h2.setCompany("Amazon");
        h2.setRole("SDE-1");
        h2.setAtsScore(82.5);
        h2.setAnalyzedAt("2026-09-15 10:00:00");

        ResumeHistory h3 = new ResumeHistory();
        h3.setCompany("Google");
        h3.setRole("Backend Developer");
        h3.setAtsScore(90.0);
        h3.setAnalyzedAt("2026-10-01 10:00:00");

        // Best Resume across user history
        BestResumeDto best = improvementService.getBestResumeRecord(List.of(h1, h2, h3));
        assertNotNull(best);
        assertEquals("Google", best.getCompany());
        assertEquals("Backend Developer", best.getRole());
        assertEquals(90.0, best.getAtsScore());

        // Resume Improvement for Amazon SDE-1 (ordered desc in repository: h2, h1)
        ResumeImprovementDto imp = improvementService.calculateResumeImprovement(List.of(h2, h1));
        assertNotNull(imp);
        assertEquals(2, imp.getHistory().size());
        assertEquals(65.0, imp.getFirstScore());
        assertEquals(82.5, imp.getLatestScore());
        assertEquals(17.5, imp.getImprovement()); // 82.5 - 65.0 = 17.5

        // Null safety
        assertNull(improvementService.getBestResumeRecord(null));
        assertNull(improvementService.getBestResumeRecord(Collections.emptyList()));
        assertNull(improvementService.calculateResumeImprovement(null));
        assertNull(improvementService.calculateResumeImprovement(Collections.emptyList()));
    }

    @Test
    @DisplayName("4. Edge cases: Empty JD, empty resume text, null inputs")
    void testEdgeCases() {
        AnalysisResponseDto emptyResponse = assemblyService.assembleAnalysis(
                null,
                "",
                "",
                "",
                "",
                0.0
        );

        assertNotNull(emptyResponse);
        assertEquals("", emptyResponse.getFilename());
        assertEquals("", emptyResponse.getCompany());
        assertEquals("", emptyResponse.getRole());
        assertEquals(0.0, emptyResponse.getAtsScore());
        assertEquals(0, emptyResponse.getMatchedSkills().size());
        assertEquals(0, emptyResponse.getMissingSkills().size());
        assertEquals(3, emptyResponse.getTopMatches().size());
        assertEquals(4, emptyResponse.getResumeHealth().size());
        assertFalse(emptyResponse.getSuggestions().isEmpty());
    }

    @Test
    @DisplayName("5. Determinism: 100 consecutive runs return identical results")
    void testDeterminism() {
        String resume = "Python, FastAPI, Docker, SQL. B.Tech. 1 project.";
        String jd = "Python, FastAPI, SQL.";

        AnalysisResponseDto baseline = assemblyService.assembleAnalysis("doc.pdf", resume, jd, "Meta", "backend engineer", 0.1);

        for (int i = 0; i < 100; i++) {
            AnalysisResponseDto current = assemblyService.assembleAnalysis("doc.pdf", resume, jd, "Meta", "backend engineer", 0.1);
            assertEquals(baseline, current);
        }
    }

    @Test
    @DisplayName("6. RoleMatchDto serializes both match_score and matchScore to fix Top Career Matches 0% display")
    void testRoleMatchDtoSerializationKeys() throws Exception {
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "test.pdf",
                "Java, Spring Boot, MySQL developer",
                "",
                "Google",
                "Java Developer",
                0.1
        );

        String json = objectMapper.writeValueAsString(response);
        JsonNode root = objectMapper.readTree(json);

        JsonNode topMatches = root.get("top_matches");
        assertNotNull(topMatches);
        assertTrue(topMatches.size() > 0);

        JsonNode firstMatch = topMatches.get(0);
        assertTrue(firstMatch.has("match_score"), "Must contain snake_case match_score key for frontend ResultsSection");
        assertTrue(firstMatch.has("matchScore"), "Must also contain camelCase matchScore for backward compatibility");
        assertTrue(firstMatch.get("match_score").asDouble() > 0.0, "Match score must be > 0% for detected skills");
    }

    @Test
    @DisplayName("7. Selected target role without JD text derives authoritative requirements from RoleCatalog")
    void testSelectedRoleRequirementsFallback() {
        // Resume with 3 of 8 Java Developer skills: Java, Spring Boot, Git
        String resume = "SKILLS\nJava, Spring Boot, Git, Photoshop, Cooking\nEDUCATION\nB.Tech";
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "resume.pdf",
                resume,
                "", // empty JD
                "Amazon",
                "Java Developer",
                0.1
        );

        // Java Developer in RoleCatalog has 8 skills: Java, Spring Boot, Hibernate, REST API, MySQL, SQL, Git, OOP
        assertEquals(8, response.getJobSkills().size());
        assertEquals(3, response.getMatchedSkills().size());
        assertTrue(response.getMatchedSkills().contains("Java"));
        assertTrue(response.getMatchedSkills().contains("Spring Boot"));
        assertTrue(response.getMatchedSkills().contains("Git"));

        // Unrelated skills (Photoshop, Cooking) must NOT enter matchedSkills or inflate skills score
        assertFalse(response.getMatchedSkills().contains("Photoshop"));
        assertFalse(response.getMatchedSkills().contains("Cooking"));

        // Missing skills should be 5
        assertEquals(5, response.getMissingSkills().size());

        // Skills score = 3/8 = 37.5% -> rounded to 38%
        assertEquals(38, response.getScoreBreakdown().getSkills());

        // V2.0 Formula: ATS score = (3 / 8) * 100 = 37.5%
        assertEquals(37.5, response.getAtsScore(), 0.001);
    }

    @Test
    @DisplayName("8. Projects provide legitimate evidence for required skills which feed matchedSkills and ATS score")
    void testProjectProvidesLegitimateSkillEvidence() {
        String resume = "EDUCATION\nB.Tech in Computer Science\n\n"
                + "PROJECTS\n"
                + "Cloud Microservices Platform\n"
                + "• Built scalable microservices using Java, Spring Boot, MySQL, and REST API.\n"
                + "• Configured CI/CD pipelines with Git.\n\n"
                + "SUMMARY\n"
                + "Passionate backend developer.";

        // Target: Java Developer (8 skills: Java, Spring Boot, Hibernate, REST API, MySQL, SQL, Git, OOP)
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "project_resume.pdf",
                resume,
                "",
                "Google",
                "Java Developer",
                0.12
        );

        // Project legitimately evidenced: Java, Spring Boot, MySQL, REST API, Git (5 of 8 skills)
        assertTrue(response.getMatchedSkills().contains("Java"));
        assertTrue(response.getMatchedSkills().contains("Spring Boot"));
        assertTrue(response.getMatchedSkills().contains("MySQL"));
        assertTrue(response.getMatchedSkills().contains("REST API"));
        assertTrue(response.getMatchedSkills().contains("Git"));
        assertEquals(5, response.getMatchedSkills().size());

        // ATS score = (5 / 8) * 100 = 62.5%
        assertEquals(62.5, response.getAtsScore(), 0.001);
    }

    @Test
    @DisplayName("9. Projects, education, and certifications alone cannot increase job-match ATS score without required skills")
    void testProjectsEducationCertsAloneCannotIncreaseAtsScore() {
        String resume = "EDUCATION\n"
                + "Ph.D. in Physics, Stanford University (2020 - 2024)\n\n"
                + "PROJECTS\n"
                + "1. Quantum Simulation Engine\n"
                + "2. Laser Spectroscopy Analyzer\n"
                + "3. High Energy Physics Model\n\n"
                + "CERTIFICATIONS\n"
                + "• Certified LabVIEW Associate Developer\n"
                + "• Advanced Optics Specialist\n"
                + "• Radiation Safety Officer";

        // Target: Java Developer
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "physics.pdf",
                resume,
                "",
                "Google",
                "Java Developer",
                0.1
        );

        // 0 matching skills
        assertEquals(0, response.getMatchedSkills().size());
        assertEquals(8, response.getMissingSkills().size());

        // ATS Score must be strictly 0.0%
        assertEquals(0.0, response.getAtsScore(), 0.001);

        // Sections reflect rich background in breakdown, but ATS job match is 0.0%
        assertEquals(0, response.getScoreBreakdown().getSkills());
        assertEquals(100, response.getScoreBreakdown().getProjects());
        assertEquals(100, response.getScoreBreakdown().getEducation());
        assertEquals(100, response.getScoreBreakdown().getCertifications());
    }

    @Test
    @DisplayName("10. ATS score and Role Match percentage share the identical matchedSkills evidence pipeline")
    void testAtsScoreAlignedWithRoleMatching() {
        String resume = "SKILLS\nJava, Spring Boot, MySQL, REST API\nEDUCATION\nB.Tech";
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "align.pdf",
                resume,
                "",
                "Google",
                "Java Developer",
                0.1
        );

        // 4 of 8 skills matched = 50.0%
        assertEquals(50.0, response.getAtsScore(), 0.001);

        // Top career match for Java Developer must also be 50.0%
        RoleMatchDto javaMatch = response.getTopMatches().stream()
                .filter(m -> "Java Developer".equalsIgnoreCase(m.getRole()))
                .findFirst()
                .orElse(null);

        assertNotNull(javaMatch);
        assertEquals(50.0, javaMatch.getMatchScore(), 0.001);
        assertEquals(response.getAtsScore(), javaMatch.getMatchScore(), 0.001);
    }

    @Test
    @DisplayName("11. Entire-resume skill evidence matches across Skills, Projects, Experience, Summary, and excludes incidental mentions")
    void testEntireResumeEvidenceAndIncidentalFilteringEndToEnd() {
        String resume = "SUMMARY\n"
                + "Developer proficient in Docker. Interested in learning Python.\n\n"
                + "SKILLS\n"
                + "Languages: Java, SQL, Photoshop\n\n"
                + "PROJECTS\n"
                + "Order API Platform\n"
                + "• Built REST APIs using Spring Boot and React.\n\n"
                + "EXPERIENCE\n"
                + "Software Engineer Intern\n"
                + "• Maintained MySQL databases and Git workflows.\n"
                + "• Attended a seminar on AWS.\n"
                + "• Participated in a workshop on Kubernetes.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science\n"
                + "Relevant Coursework: Data Structures";

        // 7 required skills: Java, Spring Boot, SQL, React, Docker, MySQL, AWS -> 6 matched, AWS missing (6/7 = 85.71%)
        String jd = "Requirements: Java, Spring Boot, SQL, React, Docker, MySQL, AWS";
        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "full_evidence.pdf",
                resume,
                jd,
                "Acme",
                "Backend Developer",
                0.1
        );

        assertTrue(response.getMatchedSkills().containsAll(List.of("Java", "Spring Boot", "SQL", "React", "Docker", "MySQL")));
        assertEquals(6, response.getMatchedSkills().size());
        assertEquals(List.of("AWS"), response.getMissingSkills());
        assertFalse(response.getResumeSummary().getSkills().contains("Python"));
        assertFalse(response.getResumeSummary().getSkills().contains("AWS"));
        assertFalse(response.getResumeSummary().getSkills().contains("Kubernetes"));
        assertTrue(response.getResumeSummary().getSkills().contains("Data Structures"));
        assertEquals(85.71, response.getAtsScore(), 0.001);
    }

    @Test
    @DisplayName("12. Option B: 5/6 React Developer yields 83.33% for ATS Score, Top Career Matches, and Suggestions")
    void testReactDeveloperFiveOfSixConsistencyAcrossAtsTopMatchesAndSuggestions() {
        // React Developer requires 6 skills: React, HTML, CSS, JavaScript, Bootstrap, Git
        // Candidate has 5 of 6 (missing Bootstrap) plus strong projects, education, and certs
        String resume = "SKILLS\n"
                + "React, HTML, CSS, JavaScript, Git\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science, Example University (2020 - 2024)\n\n"
                + "PROJECTS\n"
                + "1. Portfolio Website\n"
                + "2. Task Tracker\n"
                + "3. Weather Dashboard\n\n"
                + "CERTIFICATIONS\n"
                + "• Frontend Fundamentals\n"
                + "• Modern JavaScript\n"
                + "• Version Control Essentials";

        AnalysisResponseDto response = assemblyService.assembleAnalysis(
                "react.pdf",
                resume,
                "",
                "Acme",
                "React Developer",
                0.1
        );

        assertEquals(5, response.getMatchedSkills().size());
        assertEquals(List.of("Bootstrap"), response.getMissingSkills());

        // Option B: ATS Score MUST remain 83.33% (NOT inflated by 3 projects, education, or 3 certifications)
        assertEquals(83.33, response.getAtsScore(), 0.001);
        assertEquals(100, response.getScoreBreakdown().getProjects());
        assertEquals(100, response.getScoreBreakdown().getEducation());
        assertEquals(100, response.getScoreBreakdown().getCertifications());

        // Top Career Match for React Developer must be 83.33%
        RoleMatchDto reactMatch = response.getTopMatches().stream()
                .filter(m -> "React Developer".equals(m.getRole()))
                .findFirst()
                .orElse(null);
        assertNotNull(reactMatch);
        assertEquals(83.33, reactMatch.getMatchScore(), 0.001);
        assertEquals(response.getAtsScore(), reactMatch.getMatchScore(), 0.001);

        // Suggestions must agree with Top Career Matches[0]
        RoleMatchDto topRole = response.getTopMatches().get(0);
        String expectedSuggestion = "Your resume has the highest skill match for the '"
                + topRole.getRole() + "' role (" + Double.toString(topRole.getMatchScore()) + "% match).";
        assertTrue(response.getSuggestions().contains(expectedSuggestion),
                "Expected suggestion '" + expectedSuggestion + "' in " + response.getSuggestions());
    }

    @Test
    @DisplayName("13. Unrelated detected skills do not increase ATS Score or Role Match")
    void testUnrelatedSkillsDoNotIncreaseAtsOrRoleMatch() {
        String baseResume = "SKILLS\nReact, HTML, CSS\nEDUCATION\nB.Tech";
        String extraResume = "SKILLS\nReact, HTML, CSS, Python, Docker, Kubernetes, AWS, Azure, Excel, Tableau\nEDUCATION\nB.Tech";

        AnalysisResponseDto base = assemblyService.assembleAnalysis("a.pdf", baseResume, "", "Acme", "React Developer", 0.1);
        AnalysisResponseDto extra = assemblyService.assembleAnalysis("b.pdf", extraResume, "", "Acme", "React Developer", 0.1);

        assertEquals(50.0, base.getAtsScore(), 0.001);
        assertEquals(50.0, extra.getAtsScore(), 0.001);
        assertEquals(base.getMatchedSkills(), extra.getMatchedSkills());
    }

    @Test
    @DisplayName("14. includeEvidence=false skips extractEvidence(), omits skill_evidence key, and preserves parity with includeEvidence=true")
    void testOptionalEvidenceOptInAndParity() throws Exception {
        ResumeSectionParserService sectionParserService = new ResumeSectionParserService();
        int[] extractEvidenceCalls = {0};
        String[] lastExtractInput = {null};
        SkillEngineService countingSkillEngine = new SkillEngineService(sectionParserService) {
            @Override
            public SkillEvidenceLedger extractEvidence(String text) {
                extractEvidenceCalls[0]++;
                lastExtractInput[0] = text;
                return super.extractEvidence(text);
            }
        };
        AtsScoringService atsScoringService = new AtsScoringService();
        RoleMatchingService roleMatchingService = new RoleMatchingService(countingSkillEngine, atsScoringService);

        AnalysisAssemblyService service = new AnalysisAssemblyService(
                sectionParserService,
                countingSkillEngine,
                atsScoringService,
                roleMatchingService,
                new SuggestionService(),
                new ResumeHealthService(),
                new ResumeImprovementService()
        );

        String resume = "SUMMARY\n"
                + "Interested in learning Python.\n\n"
                + "SKILLS\n"
                + "Java, Git\n\n"
                + "PROJECTS\n"
                + "Built REST APIs using Spring Boot and MySQL.\n\n"
                + "EXPERIENCE\n"
                + "Our company migrated infrastructure to AWS.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science\n"
                + "Relevant Coursework: Data Structures";

        AnalysisResponseDto withoutEvidence = service.assembleAnalysis(
                "resume.pdf", resume, "", "Acme", "Java Developer", 0.1, null, null, false
        );
        assertEquals(0, extractEvidenceCalls[0], "extractEvidence must not run when includeEvidence=false");
        assertNull(withoutEvidence.getSkillEvidence());

        JsonNode defaultJson = objectMapper.readTree(objectMapper.writeValueAsString(withoutEvidence));
        assertFalse(defaultJson.has("skill_evidence"), "skill_evidence must be omitted when not requested");

        AnalysisResponseDto withEvidence = service.assembleAnalysis(
                "resume.pdf", resume, "", "Acme", "Java Developer", 0.1, null, null, true
        );
        assertEquals(1, extractEvidenceCalls[0], "extractEvidence must run once when includeEvidence=true");
        assertEquals(resume, lastExtractInput[0]);
        assertNotNull(withEvidence.getSkillEvidence());
        assertFalse(withEvidence.getSkillEvidence().isEmpty());

        // Exact parity on every standard analysis field
        assertEquals(withoutEvidence, withEvidence.withoutSkillEvidence());
        assertEquals(withoutEvidence.getAtsScore(), withEvidence.getAtsScore(), 0.001);
        assertEquals(withoutEvidence.getTopMatches(), withEvidence.getTopMatches());
        assertEquals(withoutEvidence.getRecommendedRoles(), withEvidence.getRecommendedRoles());
        assertEquals(withoutEvidence.getMatchedSkills(), withEvidence.getMatchedSkills());
        assertEquals(withoutEvidence.getMissingSkills(), withEvidence.getMissingSkills());

        // Non-qualifying AWS (ORG_OWNERSHIP) and Python (INCIDENTAL_MENTION) are explained without counting
        assertTrue(withEvidence.getSkillEvidence().stream()
                .anyMatch(e -> "AWS".equals(e.canonicalSkill())
                        && "EXCLUDED_OWNERSHIP".equals(e.evidenceTier())
                        && "ORG_OWNERSHIP".equals(e.reasonCode())
                        && !e.countsTowardMatch()));
        assertTrue(withEvidence.getSkillEvidence().stream()
                .anyMatch(e -> "Python".equals(e.canonicalSkill())
                        && "ASPIRATIONAL".equals(e.evidenceTier())
                        && !e.countsTowardMatch()));
    }

    @Test
    @DisplayName("15. Legacy result_json lacking skill_evidence deserializes cleanly")
    void testLegacyJsonWithoutSkillEvidenceDeserializes() throws Exception {
        AnalysisResponseDto baseline = assemblyService.assembleAnalysis(
                "legacy.pdf",
                "SKILLS\nJava, SQL\nEDUCATION\nB.Tech",
                "Java, SQL",
                "Acme",
                "Java Developer",
                0.1
        );
        String legacyJson = objectMapper.writeValueAsString(baseline);
        assertFalse(legacyJson.contains("skill_evidence"));

        AnalysisResponseDto restored = objectMapper.readValue(legacyJson, AnalysisResponseDto.class);
        assertNull(restored.getSkillEvidence());
        assertEquals(baseline.getAtsScore(), restored.getAtsScore(), 0.001);
        assertEquals(baseline.getMatchedSkills(), restored.getMatchedSkills());
    }
}
