package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.service.evidence.EvidenceTier;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class Phase35bValidationTest {

    private final ResumeSectionParserService parserService = new ResumeSectionParserService();
    private final SkillEngineService skillEngineService = new SkillEngineService(parserService);

    private void assertParity(String resume) {
        assertEquals(
                skillEngineService.detectResumeSkills(resume),
                skillEngineService.extractEvidence(resume).getQualifyingSkills(),
                "Parity mismatch for:\n" + resume
        );
    }

    @Test
    @DisplayName("P0: Inline Tech Stack:/Technologies:/Tools: inside PROJECTS or EXPERIENCE never switches to SECTION_SKILLS")
    void testInlineTechStackDoesNotLeakIntoSkillsSection() {
        String auditLeak = "EDUCATION\n"
                + "B.Tech in CSE\n\n"
                + "PROJECTS\n"
                + "My App\n"
                + "Tech Stack: Python\n"
                + "Keywords: AWS, Docker\n"
                + "Built with React.";

        Map<String, String> sections = parserService.segmentSections(auditLeak);
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
        assertFalse(sections.containsKey(ResumeSectionParserService.SECTION_SKILLS),
                "Inline Tech Stack: inside PROJECTS must NOT create SECTION_SKILLS");

        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(auditLeak);
        assertEquals(List.of("Python", "React"), ledger.getQualifyingSkills());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Python").strongestTier());
        assertEquals(ResumeSectionParserService.SECTION_PROJECTS,
                ledger.getRecordsForSkill("Python").get(0).sourceSection());
        assertEquals(EvidenceTier.KEYWORD_ONLY, ledger.bySkill().get("AWS").strongestTier());
        assertFalse(ledger.bySkill().get("AWS").countsTowardMatch());
        assertEquals(EvidenceTier.KEYWORD_ONLY, ledger.bySkill().get("Docker").strongestTier());
        assertFalse(ledger.bySkill().get("Docker").countsTowardMatch());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("React").strongestTier());
        assertParity(auditLeak);

        // Ownership guard must STILL run on lines after Tech Stack:
        String orgAfterTechStack = "PROJECTS\n"
                + "My App\n"
                + "Tech Stack: Python\n"
                + "Our company migrated to AWS.";
        assertEquals(List.of("Python"), skillEngineService.detectResumeSkills(orgAfterTechStack));
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP,
                skillEngineService.extractEvidence(orgAfterTechStack).bySkill().get("AWS").strongestTier());
        assertParity(orgAfterTechStack);

        // Technologies: and Tools: inside EXPERIENCE also remain inside EXPERIENCE
        String expResume = "EXPERIENCE\n"
                + "Software Engineer\n"
                + "Technologies: Java, Spring Boot\n"
                + "Tools: Docker\n"
                + "Keywords: Kubernetes\n\n"
                + "SKILLS\n"
                + "SQL, Git";
        Map<String, String> expSections = parserService.segmentSections(expResume);
        assertTrue(expSections.get(ResumeSectionParserService.SECTION_EXPERIENCE).contains("Technologies: Java"));
        assertTrue(expSections.get(ResumeSectionParserService.SECTION_EXPERIENCE).contains("Tools: Docker"));
        assertTrue(expSections.get(ResumeSectionParserService.SECTION_SKILLS).contains("SQL"));
        assertFalse(skillEngineService.detectResumeSkills(expResume).contains("Kubernetes"));
        assertParity(expResume);

        // Standalone TECH STACK heading outside PROJECTS/EXPERIENCE still maps to SECTION_SKILLS
        String standaloneTechStack = "EDUCATION\nB.Tech in CSE\n\nTECH STACK\nJava, SQL";
        assertTrue(parserService.segmentSections(standaloneTechStack)
                .containsKey(ResumeSectionParserService.SECTION_SKILLS));
        assertEquals(List.of("Java", "SQL"), skillEngineService.detectResumeSkills(standaloneTechStack));
        assertParity(standaloneTechStack);
    }

    @Test
    @DisplayName("P1: Unstructured contact-line filtering blocks Portfolio/Email/GitHub URLs")
    void testUnstructuredContactLineFiltering() {
        String unstructured = "Alex Doe\n"
                + "Email: java.dev@example.com\n"
                + "GitHub: https://github.com/python-dev\n"
                + "Portfolio: https://react-dev.io\n"
                + "LinkedIn: https://linkedin.com/in/aws-architect\n"
                + "Website: https://docker-app.dev";

        assertTrue(skillEngineService.detectResumeSkills(unstructured).isEmpty(),
                "Contact/URL lines in unstructured resume must NOT leak skills");
        assertParity(unstructured);

        // Legitimate unstructured evidence below contact lines stays detected
        String withEvidence = unstructured + "\nBuilt REST APIs using Spring Boot.";
        assertEquals(List.of("REST API", "Spring Boot"), skillEngineService.detectResumeSkills(withEvidence));
        assertParity(withEvidence);
    }

    @Test
    @DisplayName("P1: Expanded team ownership guards block non-personal attributions while keeping personal work")
    void testExpandedTeamOwnershipAttribution() {
        List<String> excluded = List.of(
                "EXPERIENCE\nMy team migrated the application to AWS.",
                "EXPERIENCE\nAssisted the backend team using MongoDB and Docker.",
                "EXPERIENCE\nSupported the cloud team managing Azure.",
                "EXPERIENCE\nInfrastructure managed by DevOps team using AWS and Terraform.",
                "EXPERIENCE\nWorked with the team on AWS migration."
        );
        for (String sample : excluded) {
            assertTrue(skillEngineService.detectResumeSkills(sample).isEmpty(),
                    "Expected team ownership exclusion for: " + sample);
            SkillEvidenceLedger ledger = skillEngineService.extractEvidence(sample);
            assertTrue(ledger.getQualifyingSkills().isEmpty());
            assertFalse(ledger.getRecordsByTier(EvidenceTier.EXCLUDED_OWNERSHIP).isEmpty(),
                    "Expected EXCLUDED_OWNERSHIP record for: " + sample);
            assertParity(sample);
        }

        // Legitimate personal contributions MUST remain detected
        assertEquals(List.of("Java"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nMy team and I implemented the application using Java."));
        assertEquals(List.of("AWS"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nI personally implemented the AWS deployment."));
        assertEquals(List.of("Java"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nWorked with the team to build the application using Java."));
        assertParity("EXPERIENCE\nMy team and I implemented the application using Java.");
        assertParity("EXPERIENCE\nI personally implemented the AWS deployment.");
        assertParity("EXPERIENCE\nWorked with the team to build the application using Java.");
    }

    @Test
    @DisplayName("P2 FP: Communication Systems, mechanical Spring, 8051 Street, excel verb, Spark prose, and Figma prototypes")
    void testTargetedFalsePositiveSafeguards() {
        List<String> negatives = List.of(
                "EDUCATION\nB.Tech in Electronics and Communication Engineering\nRelevant Coursework: Communication Systems",
                "PROJECTS\nBuilt mechanical Spring actuator.",
                "HEADER\n8051 Main Street, Austin TX",
                "HEADER\n8051 Oak Avenue, Suite 100",
                "SUMMARY\nExperienced in helping teams excel under tight deadlines.",
                "SUMMARY\nAbility to excel in fast-paced environments.",
                "PROJECTS\nBuilt a spark ignition controller in C.",
                "SUMMARY\nExperienced in lighting the spark of innovation across teams.",
                "PROJECTS\nBuilt design visualization prototypes in Figma."
        );
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(0)).contains("Communication"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(1)).contains("Spring Boot"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(2)).contains("Microcontrollers"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(3)).contains("Microcontrollers"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(4)).contains("Excel"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(5)).contains("Excel"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(6)).contains("Spark"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(7)).contains("Spark"));
        assertFalse(skillEngineService.detectResumeSkills(negatives.get(8)).contains("Data Visualization"));
        for (String sample : negatives) {
            assertParity(sample);
        }

        // Legitimate positives preserved
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nCommunication Skills, Excel, Spark").containsAll(List.of("Communication", "Excel", "Spark")));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nBuilt Apache Spark ETL job using Excel reports.").containsAll(List.of("ETL", "Excel", "Spark")));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nAutomated excel spreadsheets using Python.").containsAll(List.of("Excel", "Python")));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nBuilt interactive visualization dashboards in Tableau.").contains("Data Visualization"));
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\n8051, Arduino").contains("Microcontrollers"));
        assertParity("PROJECTS\nBuilt Apache Spark ETL job using Excel reports.");
    }

    @Test
    @DisplayName("P2 Recall: action verbs, Dockerized, hyphen stack, Intel 8051, data pipelines, RESTful services, and SKILLS recovery")
    void testTargetedRecallImprovements() {
        assertEquals(List.of("ETL", "Python", "SQL"),
                skillEngineService.detectResumeSkills("PROJECTS\nWrote Python scripts for ETL. Authored SQL migrations."));
        assertEquals(List.of("AWS", "Kubernetes"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nProvisioned AWS EC2 and Kubernetes clusters."));
        assertEquals(List.of("C", "Embedded C", "MySQL"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nDebugged Embedded C firmware. Tuned MySQL queries."));
        assertEquals(List.of("JUnit", "REST API"),
                skillEngineService.detectResumeSkills("PROJECTS\nValidated REST APIs with JUnit."));
        assertEquals(List.of("Docker", "FastAPI"),
                skillEngineService.detectResumeSkills("PROJECTS\nDockerized FastAPI backend."));
        assertEquals(List.of("AWS"),
                skillEngineService.detectResumeSkills("SUMMARY\nExperienced engineer leading AWS migrations."));
        assertEquals(List.of("MongoDB", "Node.js", "React"),
                skillEngineService.detectResumeSkills("PROJECTS\nE-Commerce Platform - React, Node.js, MongoDB"));
        assertEquals(List.of("Microcontrollers"),
                skillEngineService.detectResumeSkills("PROJECTS\nInterfaced LCD display with Intel 8051."));
        assertEquals(List.of("Data Processing", "Python"),
                skillEngineService.detectResumeSkills("PROJECTS\nBuilt data pipelines using Python."));
        assertEquals(List.of("Java", "REST API"),
                skillEngineService.detectResumeSkills("PROJECTS\nBuilt RESTful services in Java."));
        assertEquals(List.of("Java", "Python"),
                skillEngineService.detectResumeSkills("SKILLS\nOther Interests: Reading\nJava, Python"));

        // Ensure negative control on hyphenated narrative bullet stays excluded
        assertTrue(skillEngineService.detectResumeSkills(
                "PROJECTS\nImproved latency - reduced errors for the team in Jan 2024"
        ).isEmpty());
        // Ensure non-skill hobby continuation stays excluded
        assertTrue(skillEngineService.detectResumeSkills(
                "SKILLS\nOther Interests: Reading\nChess, Photography, Travel"
        ).isEmpty());

        assertParity("PROJECTS\nWrote Python scripts for ETL. Authored SQL migrations.\nE-Commerce Platform - React, Node.js, MongoDB");
        assertParity("SKILLS\nOther Interests: Reading\nJava, Python");
    }

    @Test
    @DisplayName("Compatibility: SkillCatalog stays at 1.0.0 with 69 canonical skills")
    void testCatalogCompatibility() {
        assertEquals("1.0.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(69, SkillCatalog.CANONICAL_SKILLS.size());
    }
}
