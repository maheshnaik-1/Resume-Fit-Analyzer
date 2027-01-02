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

            // Exact 7-key JSON contract (additive evidence_category)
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
                    "explanation",
                    "evidence_category"
            ), keys);
            assertNotNull(dto.evidenceCategory());
            assertTrue(Set.of("STRONG", "MODERATE", "WEAK", "INSUFFICIENT", "NEGATED", "THIRD_PARTY")
                    .contains(dto.evidenceCategory()));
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
        // Unknown/unapproved section must fall back conservatively to INSUFFICIENT, never STRONG/MODERATE
        assertEquals("INSUFFICIENT", dto.evidenceCategory());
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
        assertEquals("STRONG", aws.evidenceCategory());
        assertTrue(aws.countsTowardMatch());
    }

    @Test
    @DisplayName("5. Deterministic evidence categories cover all 6 values, fix NEGATED_EXPERIENCE, and fall back conservatively")
    void testSixDeterministicCategoriesNegationAndConservativeFallbacks() {
        List<SkillEvidenceRecord> records = List.of(
                record("Java", "Java", "EXPERIENCE", "Built APIs in Java", EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE"),
                record("Python", "Python", "SKILLS", "Python", EvidenceTier.DECLARED_SKILL, "SKILLS_SECTION"),
                record("Docker", "Docker", "SUMMARY", "Learning Docker", EvidenceTier.ASPIRATIONAL, "INCIDENTAL_MENTION"),
                record("SQL", "SQL", "EXPERIENCE", "Ambiguous SQL", EvidenceTier.AMBIGUOUS_HOLD, "AMBIGUOUS_CONTEXT"),
                record("Kubernetes", "Kubernetes", "SUMMARY", "No experience with Kubernetes", EvidenceTier.EXCLUDED_OWNERSHIP, "NEGATED_EXPERIENCE"),
                record("Azure", "Azure", "EXPERIENCE", "Team managed Azure", EvidenceTier.EXCLUDED_OWNERSHIP, "TEAM_OWNERSHIP")
        );

        List<SkillEvidenceSummaryDto> summaries = SkillEvidenceSummaryMapper.toSummaries(new SkillEvidenceLedger(records));
        assertEquals("STRONG", bySkill(summaries, "Java").evidenceCategory());
        assertEquals("MODERATE", bySkill(summaries, "Python").evidenceCategory());
        assertEquals("WEAK", bySkill(summaries, "Docker").evidenceCategory());
        assertEquals("INSUFFICIENT", bySkill(summaries, "SQL").evidenceCategory());
        assertEquals("THIRD_PARTY", bySkill(summaries, "Azure").evidenceCategory());

        SkillEvidenceSummaryDto negated = bySkill(summaries, "Kubernetes");
        assertEquals("NEGATED", negated.evidenceCategory());
        assertEquals("NEGATED_EXPERIENCE", negated.reasonCode());
        assertEquals("Explicitly stated as lacking experience in the resume; not counted toward match.", negated.explanation());
        assertFalse(negated.countsTowardMatch());

        // Conservative fallbacks for unknown/inconsistent combinations
        assertEquals("INSUFFICIENT", SkillEvidenceSummaryMapper.resolveEvidenceCategory(null, "ACTION_CLAUSE", "PROJECTS"));
        assertEquals("INSUFFICIENT", SkillEvidenceSummaryMapper.resolveEvidenceCategory(EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE", "OTHER"));
        assertEquals("INSUFFICIENT", SkillEvidenceSummaryMapper.resolveEvidenceCategory(EvidenceTier.DECLARED_SKILL, "SKILLS_SECTION", "OTHER"));
        assertEquals("INSUFFICIENT", SkillEvidenceSummaryMapper.resolveEvidenceCategory(EvidenceTier.EXCLUDED_OWNERSHIP, "UNKNOWN_REASON", "EXPERIENCE"));

        // Backward-compatible 6-arg DTO constructor
        SkillEvidenceSummaryDto legacy = new SkillEvidenceSummaryDto("Java", "DECLARED_SKILL", "SKILLS", true, "SKILLS_SECTION", "Listed.");
        assertNull(legacy.evidenceCategory());

        // Ledger-to-detectResumeSkills consistency check
        SkillEvidenceLedger ledger = new SkillEvidenceLedger(records);
        assertEquals(List.of("Java", "Python"), ledger.getQualifyingSkills());
    }

    private SkillEvidenceSummaryDto bySkill(List<SkillEvidenceSummaryDto> summaries, String skill) {
        return summaries.stream().filter(s -> skill.equals(s.canonicalSkill())).findFirst().orElseThrow();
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
