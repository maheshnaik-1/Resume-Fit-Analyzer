package com.resumeanalyzer.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillEvidenceSummaryDto;
import com.resumeanalyzer.service.evidence.EvidenceTier;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import com.resumeanalyzer.service.evidence.SkillEvidenceSummaryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase318ConsistencyFixesTest {

    private SkillEngineService skillEngine;

    @BeforeEach
    void setUp() {
        skillEngine = new SkillEngineService(new ResumeSectionParserService());
    }

    private Map<String, SkillEvidenceSummaryDto> summaries(String resume) {
        SkillEvidenceLedger ledger = skillEngine.extractEvidence(resume);
        assertEquals(skillEngine.detectResumeSkills(resume), ledger.getQualifyingSkills(),
                "detectResumeSkills/ledger parity mismatch for: " + resume);
        return SkillEvidenceSummaryMapper.toSummaries(ledger).stream()
                .collect(Collectors.toMap(SkillEvidenceSummaryDto::canonicalSkill, s -> s));
    }

    @Test
    @DisplayName("F1. SKILLS-section negation respects grammatical scope (comma does not end negation; contrast does)")
    void testF1SkillsSectionNegationScope() {
        // Comma alone must NOT terminate negation: both Kubernetes and Java negated
        String bothNegated = "SKILLS\nNo experience with Kubernetes, Java";
        assertTrue(skillEngine.detectResumeSkills(bothNegated).isEmpty());
        Map<String, SkillEvidenceSummaryDto> bothMap = summaries(bothNegated);
        assertEquals("NEGATED", bothMap.get("Kubernetes").evidenceCategory());
        assertEquals("NEGATED_EXPERIENCE", bothMap.get("Kubernetes").reasonCode());
        assertEquals("NEGATED", bothMap.get("Java").evidenceCategory());
        assertEquals("NEGATED_EXPERIENCE", bothMap.get("Java").reasonCode());

        // Contrast clause DOES terminate negation: Kubernetes negated, Java qualifying
        String contrast = "SKILLS\nNo experience with Kubernetes, but experienced in Java";
        assertEquals(List.of("Java"), skillEngine.detectResumeSkills(contrast));
        Map<String, SkillEvidenceSummaryDto> contrastMap = summaries(contrast);
        assertEquals("NEGATED", contrastMap.get("Kubernetes").evidenceCategory());
        assertEquals("MODERATE", contrastMap.get("Java").evidenceCategory());
        assertTrue(contrastMap.get("Java").countsTowardMatch());

        // Semicolon and separate line preserve unrelated qualifying skills
        String semi = "SKILLS\nNo experience with Kubernetes; Java, SQL";
        assertEquals(List.of("Java", "SQL"), skillEngine.detectResumeSkills(semi));
        Map<String, SkillEvidenceSummaryDto> semiMap = summaries(semi);
        assertEquals("NEGATED", semiMap.get("Kubernetes").evidenceCategory());
        assertEquals("MODERATE", semiMap.get("Java").evidenceCategory());
        assertEquals("MODERATE", semiMap.get("SQL").evidenceCategory());

        // Team/org ownership phrasing is NOT applied indiscriminately in SKILLS
        String teamLine = "SKILLS\nTeam tools: Docker, Git";
        assertEquals(List.of("Docker", "Git"), skillEngine.detectResumeSkills(teamLine));
        assertTrue(summaries(teamLine).get("Docker").countsTowardMatch());
    }

    @Test
    @DisplayName("F2. External vendor, consultant, contractor, and agency ownership are excluded without suppressing personal work")
    void testF2ExternalThirdPartyOwnership() {
        String vendor = "EXPERIENCE\nExternal vendor built the Kubernetes platform.";
        assertTrue(skillEngine.detectResumeSkills(vendor).isEmpty());
        Map<String, SkillEvidenceSummaryDto> vendorMap = summaries(vendor);
        assertEquals("THIRD_PARTY", vendorMap.get("Kubernetes").evidenceCategory());
        assertFalse(vendorMap.get("Kubernetes").countsTowardMatch());

        String consultant = "EXPERIENCE\nThird-party consultants deployed Azure pipelines.";
        assertTrue(skillEngine.detectResumeSkills(consultant).isEmpty());
        assertEquals("THIRD_PARTY", summaries(consultant).get("Azure").evidenceCategory());

        // Mixed external ownership + first-person contrast
        String mixed = "EXPERIENCE\nExternal contractor configured Docker while I built REST APIs in Java.\n"
                + "Agency handled AWS, but I personally configured Kubernetes.";
        assertEquals(List.of("Java", "Kubernetes", "REST API"), skillEngine.detectResumeSkills(mixed));
        Map<String, SkillEvidenceSummaryDto> mixedMap = summaries(mixed);
        assertEquals("THIRD_PARTY", mixedMap.get("Docker").evidenceCategory());
        assertEquals("THIRD_PARTY", mixedMap.get("AWS").evidenceCategory());
        assertEquals("STRONG", mixedMap.get("Java").evidenceCategory());
        assertEquals("STRONG", mixedMap.get("Kubernetes").evidenceCategory());

        // Candidate work FOR an external vendor remains qualifying
        String forVendor = "EXPERIENCE\n- Built payment APIs for an external vendor using Java and Spring Boot.";
        assertEquals(List.of("Java", "Spring Boot"), skillEngine.detectResumeSkills(forVendor));
    }

    @Test
    @DisplayName("F3. Tags: metadata receives KEYWORD_ONLY evidence and WEAK category without qualifying for ATS")
    void testF3TagsMetadataEvidence() {
        String tags = "PROJECTS\nTags: Java, Docker, AWS";
        assertTrue(skillEngine.detectResumeSkills(tags).isEmpty());
        Map<String, SkillEvidenceSummaryDto> map = summaries(tags);
        for (String skill : List.of("Java", "Docker", "AWS")) {
            SkillEvidenceSummaryDto dto = map.get(skill);
            assertEquals(EvidenceTier.KEYWORD_ONLY.name(), dto.evidenceTier());
            assertEquals("KEYWORD_LABEL", dto.reasonCode());
            assertEquals("WEAK", dto.evidenceCategory());
            assertFalse(dto.countsTowardMatch());
        }

        // Keywords: continues working identically
        String kw = "PROJECTS\nKeywords: Python, SQL";
        assertTrue(skillEngine.detectResumeSkills(kw).isEmpty());
        assertEquals("WEAK", summaries(kw).get("Python").evidenceCategory());

        // Protected invariants
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
    }

    @Test
    @DisplayName("F1 hardening. Negative, unfamiliar, aspirational, and cert-only clauses after 'but I am/have' stay non-qualifying; positive contrasts qualify")
    void testF1NegationContrastHardening() {
        List<String> nonQualifying = List.of(
                "SKILLS\nNo experience with Kubernetes, but I have not used Java.",
                "SKILLS\nNo experience with Kubernetes, but I have never used Java.",
                "SKILLS\nNo experience with Kubernetes, but I have zero experience with Java.",
                "SKILLS\nNo experience with Kubernetes, but I am unfamiliar with Java.",
                "SKILLS\nNo experience with Kubernetes, but I am learning Java.",
                "SKILLS\nNo experience with Kubernetes, but I have Azure certification."
        );
        for (String resume : nonQualifying) {
            assertTrue(skillEngine.detectResumeSkills(resume).isEmpty(),
                    "Expected no qualifying skills for: " + resume);
            Map<String, SkillEvidenceSummaryDto> map = summaries(resume);
            assertEquals("NEGATED", map.get("Kubernetes").evidenceCategory(), resume);
            for (SkillEvidenceSummaryDto dto : map.values()) {
                assertFalse(dto.countsTowardMatch(), "Skill must not qualify in: " + resume + " -> " + dto);
            }
        }

        // Positive contrast cases (with comma, 'while', and comma-less)
        List<String> positiveContrasts = List.of(
                "SKILLS\nNo experience with Kubernetes, but experienced in Java.",
                "SKILLS\nNo experience with Kubernetes, but I built APIs in Java.",
                "SKILLS\nNo experience with Kubernetes, but I am skilled in Java.",
                "SKILLS\nNo experience with Kubernetes, while I am skilled in Java.",
                "SKILLS\nNo experience with Kubernetes but experienced in Java."
        );
        for (String resume : positiveContrasts) {
            assertEquals(List.of("Java"), skillEngine.detectResumeSkills(resume),
                    "Expected Java to qualify for: " + resume);
            Map<String, SkillEvidenceSummaryDto> map = summaries(resume);
            assertEquals("NEGATED", map.get("Kubernetes").evidenceCategory(), resume);
            assertEquals("MODERATE", map.get("Java").evidenceCategory(), resume);
            assertTrue(map.get("Java").countsTowardMatch(), resume);
        }
    }

    @Test
    @DisplayName("F2 hardening. Passive and active multi-word external ownership qualifiers exclude third-party skills while preserving personal work")
    void testF2MultiWordExternalOwnershipHardening() {
        String passiveCloudVendor = "EXPERIENCE\n- Maintained app deployed by an external cloud vendor using AWS.";
        assertTrue(skillEngine.detectResumeSkills(passiveCloudVendor).isEmpty());
        assertEquals("THIRD_PARTY", summaries(passiveCloudVendor).get("AWS").evidenceCategory());

        String passiveThirdPartyAgency = "EXPERIENCE\n- Built by a third-party consulting agency using Azure.";
        assertTrue(skillEngine.detectResumeSkills(passiveThirdPartyAgency).isEmpty());
        assertEquals("THIRD_PARTY", summaries(passiveThirdPartyAgency).get("Azure").evidenceCategory());

        String activeExtContractor = "EXPERIENCE\n- An external contractor deployed Docker containers.";
        assertTrue(skillEngine.detectResumeSkills(activeExtContractor).isEmpty());
        assertEquals("THIRD_PARTY", summaries(activeExtContractor).get("Docker").evidenceCategory());

        String activeThirdPartyVendor = "EXPERIENCE\n- A third-party vendor migrated services to GCP.";
        assertTrue(skillEngine.detectResumeSkills(activeThirdPartyVendor).isEmpty());
        assertEquals("THIRD_PARTY", summaries(activeThirdPartyVendor).get("GCP").evidenceCategory());

        String negContrastAfterVendor = "EXPERIENCE\n- External vendor built Kubernetes, but I am unfamiliar with Docker.";
        assertTrue(skillEngine.detectResumeSkills(negContrastAfterVendor).isEmpty());
        Map<String, SkillEvidenceSummaryDto> negMap = summaries(negContrastAfterVendor);
        assertEquals("THIRD_PARTY", negMap.get("Kubernetes").evidenceCategory());
        assertEquals("THIRD_PARTY", negMap.get("Docker").evidenceCategory());

        // Work performed FOR an external vendor and personal contrast remain qualifying
        String forVendor = "EXPERIENCE\n- Built payment APIs for an external vendor using Java and Spring Boot.";
        assertEquals(List.of("Java", "Spring Boot"), skillEngine.detectResumeSkills(forVendor));

        String positiveContrast = "EXPERIENCE\n- External vendor built Kubernetes, but I am skilled in Java.";
        assertEquals(List.of("Java"), skillEngine.detectResumeSkills(positiveContrast));
        Map<String, SkillEvidenceSummaryDto> posMap = summaries(positiveContrast);
        assertEquals("THIRD_PARTY", posMap.get("Kubernetes").evidenceCategory());
        assertEquals("STRONG", posMap.get("Java").evidenceCategory());
    }

    @Test
    @DisplayName("Phase 3.18 v2 dataset validates corrected C17, F1/F2 hardening, parity, determinism, ATS Option B, and privacy")
    void testPhase318DatasetV2() throws Exception {
        ObjectMapper mapper = new ObjectMapper();
        AtsScoringService ats = new AtsScoringService();
        try (InputStream in = getClass().getResourceAsStream("/benchmark/phase318_consistency_dataset_v2.json")) {
            assertTrue(in != null, "Missing phase318_consistency_dataset_v2.json");
            JsonNode root = mapper.readTree(in);
            JsonNode cases = root.get("cases");
            assertEquals(48, cases.size());

            for (JsonNode c : cases) {
                String id = c.get("id").asText();
                String resume = c.get("resume").asText();
                String jd = c.get("jd").asText();
                Set<String> expectedSkills = new TreeSet<>();
                for (JsonNode s : c.get("expected_skills")) {
                    expectedSkills.add(s.asText());
                }
                Map<String, String> expectedCats = new TreeMap<>();
                c.get("expected_categories").fields()
                        .forEachRemaining(e -> expectedCats.put(e.getKey(), e.getValue().asText()));
                double expectedAts = c.get("expected_ats").asDouble();

                List<String> det1 = skillEngine.detectResumeSkills(resume);
                List<String> det2 = skillEngine.detectResumeSkills(resume);
                assertEquals(det1, det2, id + " nondeterministic");
                assertEquals(expectedSkills, new TreeSet<>(det1), id + " skills mismatch");

                Map<String, SkillEvidenceSummaryDto> map = summaries(resume);
                Map<String, String> actualCats = new TreeMap<>();
                for (SkillEvidenceSummaryDto dto : map.values()) {
                    actualCats.put(dto.canonicalSkill(), dto.evidenceCategory());
                    String json = mapper.writeValueAsString(dto);
                    assertFalse(json.contains("matchedText") || json.contains("sourceLine")
                            || json.contains("aliasRule") || json.contains("guardRuleId"), id + " privacy leak");
                }
                assertEquals(expectedCats, actualCats, id + " categories mismatch");

                List<String> jobSkills = skillEngine.detectJobSkills(jd);
                List<String> matched = skillEngine.calculateMatchedSkills(jobSkills, det1);
                double actualAts = ats.calculateFinalAtsScore(matched.size(), jobSkills.size());
                assertEquals(expectedAts, actualAts, 0.001, id + " ATS mismatch");
            }
        }
    }
}
