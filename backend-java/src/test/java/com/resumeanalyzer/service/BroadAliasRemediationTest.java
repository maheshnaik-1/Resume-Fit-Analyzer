package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillExclusionRegistry;
import com.resumeanalyzer.service.evidence.EvidenceTier;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BroadAliasRemediationTest {

    private final SkillEngineService skillEngineService = new SkillEngineService();

    private void assertParity(String resume) {
        assertEquals(
                skillEngineService.detectResumeSkills(resume),
                skillEngineService.extractEvidence(resume).getQualifyingSkills(),
                "Parity mismatch for resume:\n" + resume
        );
    }

    @Test
    @DisplayName("1. GitHub / GitHub Actions alone do not establish Git; explicit Git usage qualifies")
    void testGitHubToGitSafeguard() {
        List<String> negatives = List.of(
                "SKILLS\nGitHub",
                "SKILLS\nGithub",
                "PROJECTS\nHosted static portfolio using GitHub Pages.",
                "PROJECTS\nAutomated CI pipeline using GitHub Actions.",
                "SUMMARY\nActive contributor with repositories hosted on GitHub.",
                "PROJECTS\nResume Analyzer | GitHub"
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Git"),
                    "Should NOT detect Git from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\nGit, GitHub",
                "PROJECTS\nManaged feature branches using git commit and git push.",
                "EXPERIENCE\nResolved merge conflicts using Git CLI and GitHub PR reviews.",
                "SKILLS\nGit"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Git"),
                    "MUST detect Git from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("2. Software Testing, Selenium, and JUnit alone do not establish Manual Testing; explicit Manual Testing qualifies")
    void testSoftwareTestingToManualTestingSafeguard() {
        List<String> negatives = List.of(
                "SKILLS\nSoftware Testing",
                "EDUCATION\nRelevant Coursework: Software Testing",
                "EXPERIENCE\nPerformed automated software testing using Selenium and JUnit.",
                "PROJECTS\nBuilt end-to-end test suite using Selenium.",
                "SKILLS\nSelenium, JUnit"
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Manual Testing"),
                    "Should NOT detect Manual Testing from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\nManual Testing, Bug Tracking",
                "EXPERIENCE\nExecuted manual testing and regression test plans.",
                "PROJECTS\nExecuted manual testing alongside Selenium automation."
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Manual Testing"),
                    "MUST detect Manual Testing from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("3. Cisco IOS and networking references do not establish iOS Development; genuine iOS dev qualifies")
    void testIosToIosDevelopmentSafeguard() {
        List<String> negatives = List.of(
                "SKILLS\nCisco IOS, BGP, OSPF, VLAN",
                "SKILLS\nCisco iOS, Networking",
                "EXPERIENCE\nConfigured IOS routers and switches.",
                "EXPERIENCE\nManaged iOS routers and CLI upgrades.",
                "EXPERIENCE\nProvided IT support for iOS devices.",
                "PROJECTS\nTested responsive web app on iOS and Android browsers."
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("iOS Development"),
                    "Should NOT detect iOS Development from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\niOS Development, Swift, Xcode",
                "SKILLS\niOS, Swift, UIKit, SwiftUI",
                "PROJECTS\nBuilt native iOS applications using SwiftUI.",
                "SUMMARY\nExperienced in iOS app engineering with Xcode."
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("iOS Development"),
                    "MUST detect iOS Development from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("4. Person-in-charge and generic pic uses do not establish Microcontrollers; PIC MCU evidence qualifies")
    void testPicToMicrocontrollersSafeguard() {
        List<String> negatives = List.of(
                "EXPERIENCE\nServed as PIC for release deployment.",
                "PROJECTS\nBuilt a pic gallery web application using React.",
                "SKILLS\nPIC (Person in Charge)",
                "EXPERIENCE\nCompiled shared libraries with -fPIC."
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Microcontrollers"),
                    "Should NOT detect Microcontrollers from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "PROJECTS\nProgrammed PIC16F877A microcontroller in Embedded C.",
                "EXPERIENCE\nDeveloped firmware for PIC18F4550 and PIC32 boards.",
                "PROJECTS\nInterfaced sensors using Microchip PIC and Arduino.",
                "SKILLS\nPIC microcontroller, STM32"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Microcontrollers"),
                    "MUST detect Microcontrollers from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("5. Programming-language lambda expressions do not establish AWS; AWS Lambda evidence qualifies")
    void testLambdaToAwsSafeguard() {
        List<String> negatives = List.of(
                "PROJECTS\nImplemented sorting using Java lambda expressions.",
                "EXPERIENCE\nUsed Python lambda functions for data filtering.",
                "PROJECTS\nBuilt callbacks with C++ lambda syntax.",
                "EDUCATION\nRelevant Coursework: Lambda Calculus",
                "SKILLS\nLambda"
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("AWS"),
                    "Should NOT detect AWS from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "PROJECTS\nDeployed AWS Lambda functions for document parsing.",
                "PROJECTS\nBuilt serverless API using Lambda and API Gateway.",
                "EXPERIENCE\nConfigured Lambda triggers and Lambda layers.",
                "PROJECTS\nIntegrated Amazon Lambda with DynamoDB."
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("AWS"),
                    "MUST detect AWS from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("6. Unrelated S3 identifiers and academic labels do not establish AWS; Amazon/AWS S3 qualifies")
    void testS3ToAwsSafeguard() {
        List<String> negatives = List.of(
                "EDUCATION\nRelevant Coursework: S3, Data Structures",
                "EXPERIENCE\nLed Tier S3 support queue.",
                "PROJECTS\nBuilt Android utility tested on Galaxy S3.",
                "SKILLS\nS3"
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("AWS"),
                    "Should NOT detect AWS from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "PROJECTS\nStored user uploads in Amazon S3.",
                "EXPERIENCE\nManaged AWS S3 lifecycle rules and versioning.",
                "PROJECTS\nDeployed S3 buckets using boto3.",
                "PROJECTS\nBuilt media delivery from S3 with CloudFront."
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("AWS"),
                    "MUST detect AWS from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("7. Spring MVC, Spring Security, 2-digit years, and mechanical springs do not establish Spring Boot")
    void testSpringToSpringBootSafeguard() {
        List<String> negatives = List.of(
                "SKILLS\nSpring MVC, Spring Security, Spring Data",
                "EXPERIENCE\nMaintained legacy web portal using Spring MVC.",
                "EXPERIENCE\nConfigured authentication using Spring Security.",
                "EXPERIENCE\nIntern, Spring '24 cohort.",
                "EXPERIENCE\nCompleted project in Spring 24.",
                "PROJECTS\nDesigned coil Spring suspension mechanism in CAD.",
                "Graduated in Spring 2023 after Spring semester."
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Spring Boot"),
                    "Should NOT detect Spring Boot from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\nJava, Spring Boot, Spring Security, Spring MVC",
                "PROJECTS\nBuilt REST APIs using Spring Boot.",
                "Backend developer proficient in Java, Spring, Hibernate, and REST APIs.",
                "SKILLS\nSpringBoot, MySQL"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Spring Boot"),
                    "MUST detect Spring Boot from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("8. CAD, 3D, architectural, and audio visualization do not establish Data Visualization")
    void testVisualizationToDataVisualizationSafeguard() {
        List<String> negatives = List.of(
                "PROJECTS\nBuilt 3D visualization in Blender.",
                "PROJECTS\nCreated architectural visualization models.",
                "PROJECTS\nDeveloped CAD visualization plugin.",
                "PROJECTS\nImplemented audio visualization using Web Audio API.",
                "SKILLS\n3D Visualization, CAD"
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Data Visualization"),
                    "Should NOT detect Data Visualization from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\nData Visualization, Power BI, SQL",
                "PROJECTS\nBuilt interactive visualization dashboards using Power BI.",
                "PROJECTS\nCreated 3D data visualization plots in Python.",
                "SKILLS\nPython, SQL, Visualization, Power BI"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Data Visualization"),
                    "MUST detect Data Visualization from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("9. Interactions: evidence ledger tiers, ownership exclusions, alias conflicts, and JD canonical-only matching")
    void testInteractionsWithLedgerOwnershipConflictsAndJobDescriptions() {
        String resume = "SKILLS\n"
                + "Java, Git, GitHub, Manual Testing, Software Testing, Cisco IOS, PIC, S3, Lambda\n\n"
                + "EXPERIENCE\n"
                + "The team deployed AWS Lambda functions.\n"
                + "Our company uses Amazon S3 for backups.\n\n"
                + "PROJECTS\n"
                + "Built REST APIs using Spring Boot and SQL.\n"
                + "Developed serverless pipeline using Lambda triggers and S3 buckets.\n"
                + "Programmed PIC16F877A microcontroller for sensor telemetry.";

        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(resume);
        assertEquals(skillEngineService.detectResumeSkills(resume), ledger.getQualifyingSkills());

        assertEquals(EvidenceTier.DECLARED_SKILL, ledger.bySkill().get("Git").strongestTier());
        assertEquals(EvidenceTier.DECLARED_SKILL, ledger.bySkill().get("Manual Testing").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Spring Boot").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Microcontrollers").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("AWS").strongestTier());
        assertTrue(ledger.getRecordsForSkill("AWS").stream()
                .anyMatch(r -> r.evidenceTier() == EvidenceTier.EXCLUDED_OWNERSHIP && "TEAM_OWNERSHIP".equals(r.reasonCode())));
        assertTrue(ledger.getRecordsForSkill("AWS").stream()
                .anyMatch(r -> r.evidenceTier() == EvidenceTier.EXCLUDED_OWNERSHIP && "ORG_OWNERSHIP".equals(r.reasonCode())));
        assertFalse(ledger.getQualifyingSkills().contains("iOS Development"));

        // Excluded ownership alone does NOT qualify AWS via Lambda/S3
        String orgOnlyAws = "EXPERIENCE\nThe team deployed AWS Lambda and Amazon S3.";
        SkillEvidenceLedger orgLedger = skillEngineService.extractEvidence(orgOnlyAws);
        assertFalse(orgLedger.getQualifyingSkills().contains("AWS"));
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, orgLedger.bySkill().get("AWS").strongestTier());
        assertParity(orgOnlyAws);

        // Coexistence / distinct-technology registry remains unaffected
        String coexist = "SKILLS\nJava, JavaScript, AWS, Azure, C, C++";
        List<String> detected = skillEngineService.detectResumeSkills(coexist);
        assertTrue(detected.containsAll(List.of("Java", "JavaScript", "AWS", "Azure", "C", "C++")));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("AWS", "Azure"));

        // Job description detection remains strictly canonical-only
        String jd = "Seeking GitHub Pages, Software Testing, Cisco IOS, PIC, Lambda, S3, Spring MVC, and 3D visualization experience.";
        assertTrue(skillEngineService.detectJobSkills(jd).isEmpty(),
                "Job-description detection must remain canonical-only");
        assertEquals(
                List.of("Spring Boot", "Git", "Data Visualization", "Manual Testing", "iOS Development"),
                skillEngineService.detectJobSkills("Required: Spring Boot, Git, Manual Testing, iOS Development, Data Visualization")
        );
    }
}
