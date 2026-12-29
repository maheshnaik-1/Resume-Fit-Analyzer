package com.resumeanalyzer.service.evidence;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resumeanalyzer.catalog.AliasMatchType;
import com.resumeanalyzer.catalog.AliasScope;
import com.resumeanalyzer.catalog.SkillAliasRule;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillEvidenceSummaryDto;
import com.resumeanalyzer.service.ResumeSectionParserService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SkillEvidenceSummaryMapperTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    @DisplayName("1. All 9 EvidenceTier values map cleanly with approved fields and fixed explanations")
    void testAllNineEvidenceTiers() throws Exception {
        List<SkillEvidenceRecord> records = List.of(
                record("Java", "Java", "PROJECTS", "Built APIs in Java", EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE"),
                record("Python", "Python", "SKILLS", "Python", EvidenceTier.DECLARED_SKILL, null),
                record("SQL", "SQL", "EDUCATION", "Relevant Coursework: SQL", EvidenceTier.COURSEWORK_ONLY, "RELEVANT_COURSEWORK"),
                record("AWS", "AWS", "CERTIFICATIONS", "AWS Certified", EvidenceTier.CERTIFICATION_MENTION, "CERTIFICATIONS_SECTION"),
                record("Docker", "Docker", "EXPERIENCE", "Exposure context Docker", EvidenceTier.AMBIGUOUS_HOLD, null),
                record("Kubernetes", "K8s", "HEADER", "Keywords: K8s", EvidenceTier.KEYWORD_ONLY, "KEYWORD_LABEL"),
                record("React", "React", "SUMMARY", "Objective React developer", EvidenceTier.OBJECTIVE_ONLY, null),
                record("MongoDB", "MongoDB", "SUMMARY", "Interested in learning MongoDB", EvidenceTier.ASPIRATIONAL, "INCIDENTAL_MENTION"),
                record("Azure", "Azure", "EXPERIENCE", "Our company migrated to Azure", EvidenceTier.EXCLUDED_OWNERSHIP, "ORG_OWNERSHIP")
        );

        List<SkillEvidenceSummaryDto> summaries = SkillEvidenceSummaryMapper.toSummaries(new SkillEvidenceLedger(records));
        assertEquals(9, summaries.size());
        assertThrows(UnsupportedOperationException.class, () -> summaries.clear());

        Set<String> seenTiers = new HashSet<>();
        for (SkillEvidenceSummaryDto dto : summaries) {
            seenTiers.add(dto.evidenceTier());
            assertTrue(SkillEvidenceSummaryMapper.APPROVED_SOURCE_SECTIONS.contains(dto.sourceSection()),
                    "Unapproved sourceSection: " + dto.sourceSection());
            assertTrue(SkillEvidenceSummaryMapper.APPROVED_REASON_CODES.contains(dto.reasonCode()),
                    "Unapproved reasonCode: " + dto.reasonCode());
            assertNotNull(dto.explanation());
            assertFalse(dto.explanation().isBlank());

            EvidenceTier tier = EvidenceTier.valueOf(dto.evidenceTier());
            assertEquals(tier.countsTowardMatchInParityMode(), dto.countsTowardMatch());

            // Exact 6-key JSON contract
            JsonNode node = objectMapper.valueToTree(dto);
            Set<String> keys = new HashSet<>();
            Iterator<String> fieldNames = node.fieldNames();
            while (fieldNames.hasNext()) {
                keys.add(fieldNames.next());
            }
            assertEquals(Set.of(
                    "canonical_skill",
                    "evidence_tier",
                    "source_section",
                    "counts_toward_match",
                    "reason_code",
                    "explanation"
            ), keys);
        }

        assertEquals(9, seenTiers.size());
    }

    @Test
    @DisplayName("2. Privacy: matchedText, sourceLine, aliasRule, guardRuleId, and notes never leak")
    void testZeroSensitiveOrInternalDataLeakage() throws Exception {
        String canaryLine = "Built platform using K8s for CLIENT_NDA_OMEGA_999 contact secret.canary@example.com 555-0199-CANARY";
        String canaryGuard = "GUARD_INTERNAL_REGEX_42";
        String canaryNote = "INTERNAL_NOTE_DO_NOT_EXPOSE";
        SkillAliasRule rule = new SkillAliasRule(
                "K8s_CANARY_ALIAS",
                "Kubernetes",
                AliasMatchType.EXACT_SYNONYM,
                AliasScope.RESUME_ONLY,
                false,
                canaryGuard,
                canaryNote
        );

        SkillEvidenceRecord rec = new SkillEvidenceRecord(
                "Kubernetes",
                "K8s_CANARY_ALIAS",
                ResumeSectionParserService.SECTION_PROJECTS,
                canaryLine,
                EvidenceTier.DEMONSTRATED,
                "ACTION_CLAUSE",
                rule,
                true,
                SkillCatalog.CATALOG_VERSION
        );

        List<SkillEvidenceSummaryDto> summaries = SkillEvidenceSummaryMapper.toSummaries(new SkillEvidenceLedger(List.of(rec)));
        assertEquals(1, summaries.size());

        String json = objectMapper.writeValueAsString(summaries);
        assertFalse(json.contains("CLIENT_NDA_OMEGA_999"));
        assertFalse(json.contains("secret.canary@example.com"));
        assertFalse(json.contains("555-0199-CANARY"));
        assertFalse(json.contains("K8s_CANARY_ALIAS"));
        assertFalse(json.contains(canaryGuard));
        assertFalse(json.contains(canaryNote));
        assertFalse(json.contains("matchedText"));
        assertFalse(json.contains("sourceLine"));
        assertFalse(json.contains("aliasRule"));
        assertFalse(json.contains("guardRuleId"));
        assertFalse(json.contains("matched_text"));
        assertFalse(json.contains("source_line"));
        assertFalse(json.contains("alias_rule"));
        assertFalse(json.contains("guard_rule_id"));
    }

    @Test
    @DisplayName("3. Allow-list sanitization drops non-catalog skills and sanitizes unknown section/reason values")
    void testAllowListSanitization() {
        SkillEvidenceRecord unapprovedMeta = new SkillEvidenceRecord(
                "Java",
                "Java",
                "SECRET_CUSTOM_SECTION",
                "Built service in Java",
                EvidenceTier.DEMONSTRATED,
                "LEAKED_INTERNAL_REASON_XYZ",
                null,
                true,
                SkillCatalog.CATALOG_VERSION
        );
        SkillEvidenceRecord nonCatalogSkill = new SkillEvidenceRecord(
                "NON_CATALOG_CANARY_SKILL",
                "canary",
                "PROJECTS",
                "Built something",
                EvidenceTier.DEMONSTRATED,
                "ACTION_CLAUSE",
                null,
                true,
                SkillCatalog.CATALOG_VERSION
        );

        List<SkillEvidenceSummaryDto> summaries = SkillEvidenceSummaryMapper.toSummaries(
                new SkillEvidenceLedger(List.of(unapprovedMeta, nonCatalogSkill))
        );

        assertEquals(1, summaries.size());
        SkillEvidenceSummaryDto dto = summaries.get(0);
        assertEquals("Java", dto.canonicalSkill());
        assertEquals(ResumeSectionParserService.SECTION_OTHER, dto.sourceSection());
        assertEquals("DEMONSTRATED_EVIDENCE", dto.reasonCode());
        assertEquals("Supported by demonstrated usage evidence in the resume.", dto.explanation());
    }

    @Test
    @DisplayName("4. Stronger tier always wins when mapping aggregated evidence and empty/null ledger returns empty list")
    void testPrecedenceAndEmptyInputs() {
        assertTrue(SkillEvidenceSummaryMapper.toSummaries(null).isEmpty());
        assertTrue(SkillEvidenceSummaryMapper.toSummaries(SkillEvidenceLedger.empty()).isEmpty());

        SkillEvidenceRecord excluded = record("AWS", "AWS", "EXPERIENCE", "Our company uses AWS", EvidenceTier.EXCLUDED_OWNERSHIP, "ORG_OWNERSHIP");
        SkillEvidenceRecord strong = record("AWS", "AWS", "PROJECTS", "Built backend using AWS", EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE");

        List<SkillEvidenceSummaryDto> summaries = SkillEvidenceSummaryMapper.toSummaries(
                new SkillEvidenceLedger(List.of(excluded, strong))
        );

        assertEquals(1, summaries.size());
        SkillEvidenceSummaryDto aws = summaries.get(0);
        assertEquals("AWS", aws.canonicalSkill());
        assertEquals("DEMONSTRATED", aws.evidenceTier());
        assertEquals("PROJECTS", aws.sourceSection());
        assertEquals("ACTION_CLAUSE", aws.reasonCode());
        assertTrue(aws.countsTowardMatch());
    }

    private SkillEvidenceRecord record(
            String canonical,
            String matched,
            String section,
            String line,
            EvidenceTier tier,
            String reasonCode
    ) {
        return new SkillEvidenceRecord(
                canonical,
                matched,
                section,
                line,
                tier,
                reasonCode,
                null,
                tier.countsTowardMatchInParityMode(),
                SkillCatalog.CATALOG_VERSION
        );
    }
}
