package com.resumeanalyzer.service.evidence;

import com.resumeanalyzer.catalog.AliasMatchType;
import com.resumeanalyzer.catalog.AliasScope;
import com.resumeanalyzer.catalog.SkillAliasRule;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.service.ResumeSectionParserService;
import com.resumeanalyzer.service.SkillEngineService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class SkillEvidenceLedgerTest {

    private final SkillEngineService skillEngineService = new SkillEngineService();

    @Test
    @DisplayName("1. All 9 EvidenceTier values exist in strict strength order with parity qualification flags")
    void testEvidenceTierOrderAndQualification() {
        EvidenceTier[] values = EvidenceTier.values();
        assertEquals(9, values.length);
        assertEquals(EvidenceTier.DEMONSTRATED, values[0]);
        assertEquals(EvidenceTier.DECLARED_SKILL, values[1]);
        assertEquals(EvidenceTier.COURSEWORK_ONLY, values[2]);
        assertEquals(EvidenceTier.CERTIFICATION_MENTION, values[3]);
        assertEquals(EvidenceTier.AMBIGUOUS_HOLD, values[4]);
        assertEquals(EvidenceTier.KEYWORD_ONLY, values[5]);
        assertEquals(EvidenceTier.OBJECTIVE_ONLY, values[6]);
        assertEquals(EvidenceTier.ASPIRATIONAL, values[7]);
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, values[8]);

        assertTrue(EvidenceTier.DEMONSTRATED.isStrongerThan(EvidenceTier.DECLARED_SKILL));
        assertTrue(EvidenceTier.DECLARED_SKILL.isStrongerThan(EvidenceTier.COURSEWORK_ONLY));
        assertTrue(EvidenceTier.COURSEWORK_ONLY.isStrongerThan(EvidenceTier.CERTIFICATION_MENTION));
        assertTrue(EvidenceTier.ASPIRATIONAL.isStrongerThan(EvidenceTier.EXCLUDED_OWNERSHIP));
        assertFalse(EvidenceTier.ASPIRATIONAL.isStrongerThan(EvidenceTier.DEMONSTRATED));

        assertTrue(EvidenceTier.DEMONSTRATED.countsTowardMatchInParityMode());
        assertTrue(EvidenceTier.DECLARED_SKILL.countsTowardMatchInParityMode());
        assertTrue(EvidenceTier.COURSEWORK_ONLY.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.CERTIFICATION_MENTION.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.AMBIGUOUS_HOLD.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.KEYWORD_ONLY.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.OBJECTIVE_ONLY.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.ASPIRATIONAL.countsTowardMatchInParityMode());
        assertFalse(EvidenceTier.EXCLUDED_OWNERSHIP.countsTowardMatchInParityMode());
    }

    @Test
    @DisplayName("2. SkillEvidenceRecord truncates sourceLine safely to 140 chars while preserving matchedText verbatim")
    void testRecordTruncationAndValidation() {
        String longMatchedText = "Security Information and Event Management";
        String prefix = "A".repeat(139);
        // Place a UTF-16 surrogate pair (rocket emoji) right across index 139-140
        String lineWithSurrogate = prefix + "\uD83D\uDE80" + " trailing text with " + longMatchedText;
        SkillAliasRule rule = new SkillAliasRule(
                longMatchedText, "SIEM", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null
        );

        SkillEvidenceRecord rec = new SkillEvidenceRecord(
                "SIEM",
                longMatchedText,
                ResumeSectionParserService.SECTION_EXPERIENCE,
                lineWithSurrogate,
                EvidenceTier.DEMONSTRATED,
                "ACTION_CLAUSE",
                rule,
                true,
                SkillCatalog.CATALOG_VERSION
        );

        assertEquals(139, rec.sourceLine().length(), "Must not split trailing high surrogate at char 140");
        assertFalse(Character.isHighSurrogate(rec.sourceLine().charAt(rec.sourceLine().length() - 1)));
        assertEquals(longMatchedText, rec.matchedText(), "matchedText must be preserved verbatim");
        assertEquals(rule, rec.aliasRule());
        assertEquals("1.0.0", rec.catalogVersion());

        // Reject contradictory countsTowardMatch vs evidenceTier
        assertThrows(IllegalArgumentException.class, () -> new SkillEvidenceRecord(
                "Python", "Python", "SKILLS", "Interested in learning Python",
                EvidenceTier.ASPIRATIONAL, "INCIDENTAL", null, true, "1.0.0"
        ));
        assertThrows(IllegalArgumentException.class, () -> new SkillEvidenceRecord(
                "Java", "Java", "SKILLS", "Java",
                EvidenceTier.DECLARED_SKILL, null, null, false, "1.0.0"
        ));
    }

    @Test
    @DisplayName("3. AggregatedSkillEvidence validates canonical skill consistency and stronger-tier-wins precedence")
    void testAggregatedSkillEvidenceValidationAndPrecedence() {
        SkillEvidenceRecord asp = new SkillEvidenceRecord(
                "Python", "Python", "SUMMARY", "Interested in learning Python",
                EvidenceTier.ASPIRATIONAL, "INCIDENTAL_MENTION", null, false, "1.0.0"
        );
        SkillEvidenceRecord demo = new SkillEvidenceRecord(
                "Python", "Python", "PROJECTS", "Built automation script in Python",
                EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE", null, true, "1.0.0"
        );
        SkillEvidenceRecord javaRec = new SkillEvidenceRecord(
                "Java", "Java", "SKILLS", "Java",
                EvidenceTier.DECLARED_SKILL, null, null, true, "1.0.0"
        );

        AggregatedSkillEvidence agg = AggregatedSkillEvidence.fromRecords("Python", List.of(asp, demo));
        assertEquals("Python", agg.canonicalSkill());
        assertEquals(EvidenceTier.DEMONSTRATED, agg.strongestTier());
        assertTrue(agg.countsTowardMatch());
        assertEquals(2, agg.records().size());
        assertThrows(UnsupportedOperationException.class, () -> agg.records().clear());

        // Mixed canonical skills rejected
        assertThrows(IllegalArgumentException.class,
                () -> AggregatedSkillEvidence.fromRecords("Python", List.of(demo, javaRec)));
        // Empty / null rejected
        assertThrows(IllegalArgumentException.class,
                () -> AggregatedSkillEvidence.fromRecords("Python", List.of()));
        // Contradictory direct constructor arguments rejected
        assertThrows(IllegalArgumentException.class,
                () -> new AggregatedSkillEvidence("Python", EvidenceTier.ASPIRATIONAL, true, List.of(asp)));
        assertThrows(IllegalArgumentException.class,
                () -> new AggregatedSkillEvidence("Python", EvidenceTier.ASPIRATIONAL, false, List.of(asp, demo)));
    }

    @Test
    @DisplayName("4. Ledger preserves section/alias provenance and stays strictly immutable")
    void testProvenanceCaptureAndImmutability() {
        String resume = "SUMMARY\n"
                + "Interested in learning Python.\n\n"
                + "SKILLS\n"
                + "Java, K8s\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science\n"
                + "Relevant Coursework: Data Structures\n\n"
                + "PROJECTS\n"
                + "Order API\n"
                + "Built REST APIs using Spring Boot.\n\n"
                + "CERTIFICATIONS\n"
                + "AWS Certified Cloud Practitioner";

        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resume);

        assertEquals(skillEngineService.detectResumeSkills(resume), ledger.getQualifyingSkills());

        assertEquals(EvidenceTier.DECLARED_SKILL, ledger.bySkill().get("Java").strongestTier());
        assertEquals(EvidenceTier.DECLARED_SKILL, ledger.bySkill().get("Kubernetes").strongestTier());
        assertEquals("K8s", ledger.getRecordsForSkill("Kubernetes").get(0).matchedText());
        assertNotNull(ledger.getRecordsForSkill("Kubernetes").get(0).aliasRule());
        assertEquals(EvidenceTier.COURSEWORK_ONLY, ledger.bySkill().get("Data Structures").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Spring Boot").strongestTier());

        // Non-qualifying provenance captured without inflating qualifyingSkills
        assertFalse(ledger.getQualifyingSkills().contains("Python"));
        assertEquals(EvidenceTier.ASPIRATIONAL, ledger.bySkill().get("Python").strongestTier());
        assertFalse(ledger.bySkill().get("Python").countsTowardMatch());

        assertFalse(ledger.getQualifyingSkills().contains("AWS"));
        assertEquals(EvidenceTier.CERTIFICATION_MENTION, ledger.bySkill().get("AWS").strongestTier());
        assertFalse(ledger.bySkill().get("AWS").countsTowardMatch());

        // Strict immutability
        assertThrows(UnsupportedOperationException.class, () -> ledger.records().clear());
        assertThrows(UnsupportedOperationException.class, () -> ledger.bySkill().clear());
        assertThrows(UnsupportedOperationException.class, () -> ledger.getQualifyingSkills().add("X"));
    }

    @Test
    @DisplayName("5. Exact parity: extractEvidence().getQualifyingSkills() matches detectResumeSkills() across all scenarios")
    void testExactParityWithDetectResumeSkills() throws Exception {
        List<String> samples = List.of(
                "",
                "   ",
                "SKILLS\nJava, JavaScript, C, C++, Objective-C, React.js, Node.js, JS",
                "SKILLS\nNode.js developer",
                "SKILLS\nReact.js developer",
                "SKILLS\nVue.js developer",
                "PROJECTS\nBuilt backend APIs using Node.js and JavaScript.",
                "EXPERIENCE\nOur company migrated its infrastructure to AWS.\nCollaborated with a team managing Azure infrastructure.\nWorked on a project where the team used MongoDB; my responsibility was frontend development.",
                "Keywords: Java, Docker, AWS",
                "SUMMARY\nInterested in learning Docker, but developed applications using Spring Boot.\nWith a passion for Python.\nSeeking a role involving Machine Learning.",
                "Interested in learning Python.\nCompleted a course in Machine Learning.\nDeveloped REST APIs using Spring Boot.\nBuilt a React frontend.\nTech Stack: MySQL, Git",
                "EDUCATION\nB.Tech in Mechanical Engineering\nRelevant Coursework: SQL, Data Structures",
                "SKILLS\nSpring, Software Testing, GitHub, iOS, Visualization"
        );

        for (String sample : samples) {
            assertEquals(
                    skillEngineService.detectResumeSkills(sample),
                    skillEngineService.extractEvidence(sample).getQualifyingSkills(),
                    "Parity mismatch for sample: " + sample
            );
        }

        // Null parity
        assertEquals(
                skillEngineService.detectResumeSkills(null),
                skillEngineService.extractEvidence(null).getQualifyingSkills()
        );

        // Portable real-world resume fixture parity
        try (InputStream is = getClass().getResourceAsStream("/portable-real-world-resume.txt")) {
            assertNotNull(is);
            String fixture = new String(is.readAllBytes(), StandardCharsets.UTF_8);
            assertEquals(
                    skillEngineService.detectResumeSkills(fixture),
                    skillEngineService.extractEvidence(fixture).getQualifyingSkills()
            );
        }
    }

    @Test
    @DisplayName("6. Phase 3.4c-2 ledger records KEYWORD_ONLY and dotted-tech DEMONSTRATED provenance with exact parity")
    void testKeywordOnlyAndDottedTechLedgerProvenance() {
        String resume = "Alex Doe\n"
                + "Keywords: Java, Docker, AWS\n\n"
                + "SKILLS\n"
                + "Technical Skills: Python\n\n"
                + "PROJECTS\n"
                + "Built a project using Node.js and JavaScript.\n"
                + "Developed a frontend using React.js.\n"
                + "Keywords: Kubernetes, MySQL\n\n"
                + "SUMMARY\n"
                + "Interested in learning React.js and Git.";

        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resume);
        assertEquals(skillEngineService.detectResumeSkills(resume), ledger.getQualifyingSkills());
        assertEquals(List.of("JavaScript", "Node.js", "Python", "React"), ledger.getQualifyingSkills());

        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Node.js").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("JavaScript").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("React").strongestTier());
        assertEquals(EvidenceTier.DECLARED_SKILL, ledger.bySkill().get("Python").strongestTier());

        // Excluded Keywords: entries captured strictly as KEYWORD_ONLY with reasonCode = KEYWORD_LABEL
        List<SkillEvidenceRecord> keywordRecords = ledger.getRecordsByTier(EvidenceTier.KEYWORD_ONLY);
        assertEquals(5, keywordRecords.size());
        for (SkillEvidenceRecord rec : keywordRecords) {
            assertEquals("KEYWORD_LABEL", rec.reasonCode());
            assertFalse(rec.countsTowardMatch());
        }
        assertFalse(ledger.getQualifyingSkills().contains("Java"));
        assertFalse(ledger.getQualifyingSkills().contains("Docker"));
        assertFalse(ledger.getQualifyingSkills().contains("AWS"));
        assertFalse(ledger.getQualifyingSkills().contains("Kubernetes"));
        assertFalse(ledger.getQualifyingSkills().contains("MySQL"));

        // Aspirational dotted tech stripped cleanly & recorded as ASPIRATIONAL
        assertEquals(EvidenceTier.ASPIRATIONAL, ledger.bySkill().get("Git").strongestTier());
        assertFalse(ledger.bySkill().get("Git").countsTowardMatch());
    }

    @Test
    @DisplayName("7. Phase 3.4c-3 ledger records ORG_OWNERSHIP / TEAM_OWNERSHIP and preserves stronger personal evidence")
    void testOwnershipLedgerProvenanceAndParity() {
        String resume = "EXPERIENCE\n"
                + "Our company migrated its infrastructure to AWS.\n"
                + "Collaborated with a team managing Azure.\n"
                + "Worked on a project where the team used MongoDB; my responsibility was frontend.\n"
                + "The organization uses Java and Spring Boot.\n"
                + "Worked alongside developers using React.\n"
                + "The team managed Kubernetes, but I personally configured Docker containers.\n\n"
                + "PROJECTS\n"
                + "Built a project using AWS EC2.\n"
                + "Implemented MongoDB integration.\n"
                + "Contributed to developing a React application.";

        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resume);
        assertEquals(skillEngineService.detectResumeSkills(resume), ledger.getQualifyingSkills());
        assertEquals(List.of("AWS", "Docker", "MongoDB", "React"), ledger.getQualifyingSkills());

        // Excluded-only skills stay non-qualifying with exact reason codes
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, ledger.bySkill().get("Azure").strongestTier());
        assertFalse(ledger.bySkill().get("Azure").countsTowardMatch());
        assertEquals("TEAM_OWNERSHIP", ledger.getRecordsForSkill("Azure").get(0).reasonCode());

        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, ledger.bySkill().get("Java").strongestTier());
        assertFalse(ledger.bySkill().get("Java").countsTowardMatch());
        assertEquals("ORG_OWNERSHIP", ledger.getRecordsForSkill("Java").get(0).reasonCode());

        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, ledger.bySkill().get("Spring Boot").strongestTier());
        assertFalse(ledger.bySkill().get("Spring Boot").countsTowardMatch());
        assertEquals("ORG_OWNERSHIP", ledger.getRecordsForSkill("Spring Boot").get(0).reasonCode());

        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, ledger.bySkill().get("Kubernetes").strongestTier());
        assertFalse(ledger.bySkill().get("Kubernetes").countsTowardMatch());
        assertEquals("TEAM_OWNERSHIP", ledger.getRecordsForSkill("Kubernetes").get(0).reasonCode());

        // Stronger independent evidence ALWAYS wins over excluded ownership records
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("AWS").strongestTier());
        assertTrue(ledger.bySkill().get("AWS").countsTowardMatch());
        assertTrue(ledger.getRecordsForSkill("AWS").stream()
                .anyMatch(r -> r.evidenceTier() == EvidenceTier.EXCLUDED_OWNERSHIP && "ORG_OWNERSHIP".equals(r.reasonCode())));

        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("MongoDB").strongestTier());
        assertTrue(ledger.bySkill().get("MongoDB").countsTowardMatch());
        assertTrue(ledger.getRecordsForSkill("MongoDB").stream()
                .anyMatch(r -> r.evidenceTier() == EvidenceTier.EXCLUDED_OWNERSHIP && "TEAM_OWNERSHIP".equals(r.reasonCode())));

        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("React").strongestTier());
        assertTrue(ledger.bySkill().get("React").countsTowardMatch());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Docker").strongestTier());

        // Rule 3 disabled: passive-voice personal achievement remains DEMONSTRATED (no AMBIGUOUS_HOLD emitted)
        String passive = "EXPERIENCE\nServices were deployed using Docker.";
        SkillEvidenceLedger passiveLedger = skillEngineService.extractEvidence(passive);
        assertEquals(skillEngineService.detectResumeSkills(passive), passiveLedger.getQualifyingSkills());
        assertEquals(List.of("Docker"), passiveLedger.getQualifyingSkills());
        assertTrue(passiveLedger.getRecordsByTier(EvidenceTier.AMBIGUOUS_HOLD).isEmpty());
    }
}
