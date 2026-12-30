package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.RequirementAnalysisDto;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase310RequirementIntegrationTest {

    private AnalysisAssemblyService assemblyService;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        ResumeSectionParserService sectionParserService = new ResumeSectionParserService();
        SkillEngineService skillEngineService = new SkillEngineService(sectionParserService);
        AtsScoringService atsScoringService = new AtsScoringService();
        RoleMatchingService roleMatchingService = new RoleMatchingService(skillEngineService, atsScoringService);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
        JobRequirementIntelligenceService reqService = new JobRequirementIntelligenceService(sectionParserService, fixedClock);

        assemblyService = new AnalysisAssemblyService(
                sectionParserService,
                skillEngineService,
                atsScoringService,
                roleMatchingService,
                new SuggestionService(),
                new ResumeHealthService(),
                new ResumeImprovementService(),
                reqService
        );
        objectMapper = new ObjectMapper();
    }

    @Test
    @DisplayName("1. AnalysisAssemblyService integrates experience, education, and certification requirement comparisons without altering ATS Option B")
    void testRequirementAnalysisIntegrationAndAtsInvariance() throws Exception {
        String jd = "Required:\n"
                + "- Java, SQL.\n"
                + "- 3+ years of Java experience.\n"
                + "- B.Tech / B.E. in Computer Science.\n"
                + "- AWS Certified Solutions Architect.\n"
                + "Preferred:\n"
                + "- CKA certification.";

        String strongResume = "SKILLS\nJava, SQL\n\n"
                + "EXPERIENCE\nJava Software Engineer | Acme | Jan 2022 - Dec 2025\n\n"
                + "EDUCATION\nB.Tech in Computer Science (2017 - 2021)\n\n"
                + "CERTIFICATIONS\n- AWS Certified Solutions Architect";

        String minimalResume = "SKILLS\nJava, SQL\n\n"
                + "EDUCATION\nB.Com (2019 - 2022)\n\n"
                + "CERTIFICATIONS\n- Planning to pursue AWS Certified Solutions Architect";

        AnalysisResponseDto strong = assemblyService.assembleAnalysis("strong.pdf", strongResume, jd, "Acme", "Backend Developer", 0.1);
        AnalysisResponseDto minimal = assemblyService.assembleAnalysis("minimal.pdf", minimalResume, jd, "Acme", "Backend Developer", 0.1);

        // ATS Option B depends strictly on matched required skills / total required skills (2/3 = 66.67%;
        // AWS token appears inside "AWS Certified Solutions Architect" and neither resume lists AWS under SKILLS/EXPERIENCE)
        assertEquals(List.of("Java", "SQL", "AWS"), strong.getJobSkills());
        assertEquals(66.67, strong.getAtsScore(), 0.0001);
        assertEquals(66.67, minimal.getAtsScore(), 0.0001);
        assertEquals(strong.getMatchedSkills(), minimal.getMatchedSkills());
        assertEquals(strong.getTopMatches(), minimal.getTopMatches());

        // Requirement analysis populated with sanitized snake_case structure
        RequirementAnalysisDto strongReq = strong.getRequirementAnalysis();
        assertNotNull(strongReq);
        assertEquals(1, strongReq.experience().size());
        assertEquals("SATISFIED", strongReq.experience().get(0).status());
        assertEquals("MANDATORY", strongReq.experience().get(0).level());

        assertEquals(1, strongReq.education().size());
        assertEquals("SATISFIED", strongReq.education().get(0).status());

        assertEquals(2, strongReq.certifications().size());
        assertTrue(strongReq.certifications().stream()
                .anyMatch(c -> c.requirementLabel().contains("AWS Certified Solutions Architect") && "SATISFIED".equals(c.status())));
        assertTrue(strongReq.certifications().stream()
                .anyMatch(c -> c.requirementLabel().contains("CKA") && "MISSING".equals(c.status()) && "PREFERRED".equals(c.level())));

        // Minimal resume exposes MISSING / INSUFFICIENT_EVIDENCE without changing ATS score
        RequirementAnalysisDto minimalReq = minimal.getRequirementAnalysis();
        assertEquals("INSUFFICIENT_EVIDENCE", minimalReq.experience().get(0).status());
        assertEquals("MISSING", minimalReq.education().get(0).status());
        assertTrue(minimalReq.certifications().stream()
                .anyMatch(c -> c.requirementLabel().contains("AWS Certified Solutions Architect")
                        && "INSUFFICIENT_EVIDENCE".equals(c.status())));

        // JSON contract uses snake_case and leaks neither raw resume text nor sourceClause
        String json = objectMapper.writeValueAsString(strong);
        JsonNode root = objectMapper.readTree(json);
        assertTrue(root.has("requirement_analysis"));
        assertTrue(root.get("requirement_analysis").has("experience"));
        assertTrue(root.get("requirement_analysis").has("education"));
        assertTrue(root.get("requirement_analysis").has("certifications"));
        assertTrue(root.get("requirement_analysis").get("experience").get(0).has("requirement_label"));
        assertTrue(root.get("requirement_analysis").get("experience").get(0).has("evidence_references"));
        assertFalse(json.contains("source_clause"));
        assertFalse(json.contains("sourceClause"));
    }

    @Test
    @DisplayName("2. Blank JD and skill-only JD omit requirement_analysis to preserve the 18-key API contract")
    void testEmptyAndSkillOnlyJd() throws Exception {
        AnalysisResponseDto blankJd = assemblyService.assembleAnalysis("r.pdf", "SKILLS\nJava, SQL", "", "Acme", "Java Developer", 0.1);
        assertNull(blankJd.getRequirementAnalysis());
        assertFalse(objectMapper.readTree(objectMapper.writeValueAsString(blankJd)).has("requirement_analysis"));

        AnalysisResponseDto skillOnly = assemblyService.assembleAnalysis("r.pdf", "SKILLS\nJava, SQL", "Required: Java, SQL.", "Acme", "Java Developer", 0.1);
        assertNull(skillOnly.getRequirementAnalysis());
        assertFalse(objectMapper.readTree(objectMapper.writeValueAsString(skillOnly)).has("requirement_analysis"));
        assertEquals(100.0, skillOnly.getAtsScore(), 0.0001);
    }

    @Test
    @DisplayName("3. Historical JSON without requirement_analysis deserializes cleanly and withoutSkillEvidence() preserves requirement_analysis")
    void testHistoricalCompatibilityAndPersistenceCopy() throws Exception {
        String legacyJson = "{\"filename\":\"old.pdf\",\"company\":\"Acme\",\"role\":\"Java Developer\","
                + "\"ats_score\":50.0,\"job_skills\":[\"Java\",\"SQL\"],\"matched_skills\":[\"Java\"],\"missing_skills\":[\"SQL\"]}";
        AnalysisResponseDto restored = objectMapper.readValue(legacyJson, AnalysisResponseDto.class);
        assertNull(restored.getRequirementAnalysis());
        assertEquals(50.0, restored.getAtsScore(), 0.0001);

        // withoutSkillEvidence() drops skill_evidence while retaining requirement_analysis
        AnalysisResponseDto withBoth = assemblyService.assembleAnalysis(
                "r.pdf",
                "SKILLS\nJava, SQL\nEDUCATION\nB.Tech in Computer Science",
                "Required: Java, SQL, B.Tech in Computer Science.",
                "Acme",
                "Backend Developer",
                0.1,
                null,
                null,
                true
        );
        assertNotNull(withBoth.getSkillEvidence());
        assertNotNull(withBoth.getRequirementAnalysis());

        AnalysisResponseDto persisted = withBoth.withoutSkillEvidence();
        assertNull(persisted.getSkillEvidence());
        assertEquals(withBoth.getRequirementAnalysis(), persisted.getRequirementAnalysis());
        assertFalse(persisted.getRequirementAnalysis().education().isEmpty());

        // Invariants unchanged
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
    }
}
