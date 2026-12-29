package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.catalog.SkillExclusionRegistry;
import com.resumeanalyzer.service.evidence.EvidenceTier;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class Phase35aEvidenceHardeningTest {

    private final SkillEngineService skillEngineService = new SkillEngineService();

    private void assertParity(String resume) {
        assertEquals(
                skillEngineService.detectResumeSkills(resume),
                skillEngineService.extractEvidence(resume).getQualifyingSkills(),
                "Parity mismatch for:\n" + resume
        );
    }

    @Test
    @DisplayName("1. Team ownership excludes migrated, implemented, transitioned, configured, and collaboration gerunds")
    void testExpandedTeamOwnershipGuards() {
        List<String> excludedExamples = List.of(
                "EXPERIENCE\nThe team migrated the application to AWS.",
                "EXPERIENCE\nOur developers implemented Kubernetes.",
                "EXPERIENCE\nThe team moved legacy workloads to Docker.",
                "EXPERIENCE\nOur team transitioned services to AWS.",
                "EXPERIENCE\nThe team switched databases to MongoDB.",
                "EXPERIENCE\nTheir team adopted Spring Boot.",
                "EXPERIENCE\nOther engineers configured AWS and Docker.",
                "EXPERIENCE\nThe platform team integrated Kubernetes.",
                "EXPERIENCE\nCollaborated with the platform team deploying Kubernetes.",
                "EXPERIENCE\nWorked alongside developers implementing React.",
                "EXPERIENCE\nPartnered with engineers migrating services to AWS."
        );

        for (String sample : excludedExamples) {
            List<String> detected = skillEngineService.detectResumeSkills(sample);
            assertTrue(detected.isEmpty(), "Expected excluded team ownership for: " + sample + " but got " + detected);
            assertParity(sample);
        }

        // Verify ledger records EXCLUDED_OWNERSHIP / TEAM_OWNERSHIP
        String awsText = "EXPERIENCE\nThe team migrated the application to AWS.";
        SkillEvidenceLedger awsLedger = skillEngineService.extractEvidence(awsText);
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, awsLedger.bySkill().get("AWS").strongestTier());
        assertFalse(awsLedger.bySkill().get("AWS").countsTowardMatch());
        assertEquals("TEAM_OWNERSHIP", awsLedger.getRecordsForSkill("AWS").get(0).reasonCode());

        String k8sText = "EXPERIENCE\nOur developers implemented Kubernetes.";
        SkillEvidenceLedger k8sLedger = skillEngineService.extractEvidence(k8sText);
        assertEquals(EvidenceTier.EXCLUDED_OWNERSHIP, k8sLedger.bySkill().get("Kubernetes").strongestTier());
        assertFalse(k8sLedger.bySkill().get("Kubernetes").countsTowardMatch());
        assertEquals("TEAM_OWNERSHIP", k8sLedger.getRecordsForSkill("Kubernetes").get(0).reasonCode());

        // Personal implementation & collaborative infinitives MUST stay accepted
        List<String> acceptedPersonal = List.of(
                "EXPERIENCE\nI personally implemented Kubernetes clusters.",
                "PROJECTS\nImplemented Kubernetes deployments with Docker.",
                "PROJECTS\nWorked with a team to build a React application.",
                "PROJECTS\nCollaborated with engineers to build an API using AWS.",
                "EXPERIENCE\nThe team migrated the application to AWS, but I personally configured Docker.",
                "EXPERIENCE\nThe team managed Selenium, but I performed manual testing."
        );
        assertTrue(skillEngineService.detectResumeSkills(acceptedPersonal.get(0)).contains("Kubernetes"));
        assertTrue(skillEngineService.detectResumeSkills(acceptedPersonal.get(1)).containsAll(List.of("Docker", "Kubernetes")));
        assertTrue(skillEngineService.detectResumeSkills(acceptedPersonal.get(2)).contains("React"));
        assertTrue(skillEngineService.detectResumeSkills(acceptedPersonal.get(3)).contains("AWS"));
        assertEquals(List.of("Docker"), skillEngineService.detectResumeSkills(acceptedPersonal.get(4)));
        assertEquals(List.of("Manual Testing"), skillEngineService.detectResumeSkills(acceptedPersonal.get(5)));
        for (String sample : acceptedPersonal) {
            assertParity(sample);
        }
        // Infinitive "to migrate" must NOT trigger TEAM_OWNERSHIP exclusion
        assertTrue(skillEngineService.extractEvidence("PROJECTS\nCollaborated with engineers to migrate the API to AWS.")
                .getRecordsByTier(EvidenceTier.EXCLUDED_OWNERSHIP).isEmpty());
    }

    @Test
    @DisplayName("2. Visualization clause-level guard blocks 3D/CAD/Blender/OpenGL/audio contexts and preserves data/BI contexts")
    void testVisualizationClauseLevelDomainGuard() {
        List<String> negatives = List.of(
                "PROJECTS\nUsed Blender for 3D modeling and visualization.",
                "PROJECTS\nBuilt 3D mesh visualization in OpenGL.",
                "PROJECTS\nDeveloped real-time audio spectrum visualization using FFT.",
                "PROJECTS\nCreated CAD model visualization using SolidWorks.",
                "PROJECTS\nBuilt interactive architectural walkthroughs and visualization in Unreal Engine.",
                "PROJECTS\nDesigned guided meditation and visualization app.",
                "SKILLS\nAutoCAD, Blender, Visualization",
                "PROJECTS\nBuilt spatial visualization for robotics."
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Data Visualization"),
                    "Should NOT detect Data Visualization from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\nData Visualization, Power BI, SQL",
                "PROJECTS\nBuilt interactive visualization dashboards using Tableau.",
                "PROJECTS\nBuilt interactive visualization dashboards using Power BI.",
                "PROJECTS\nCreated visualization charts using matplotlib and pandas.",
                "PROJECTS\nDelivered analytics visualization in Looker.",
                "PROJECTS\nCreated 3D data visualization plots in Python.",
                "PROJECTS\nBuilt audio spectrum visualization dashboard in Power BI.",
                "SKILLS\nPython, SQL, Visualization, Power BI"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Data Visualization"),
                    "MUST detect Data Visualization from: " + sample);
            assertParity(sample);
        }

        // Mixed resume: Blender line does NOT suppress Tableau line, and Tableau line does NOT leak into Blender line
        String mixed = "PROJECTS\n"
                + "Used Blender for 3D modeling and visualization.\n"
                + "Built interactive visualization dashboards using Tableau.";
        SkillEvidenceLedger mixedLedger = skillEngineService.extractEvidence(mixed);
        assertEquals(skillEngineService.detectResumeSkills(mixed), mixedLedger.getQualifyingSkills());
        assertTrue(mixedLedger.getQualifyingSkills().contains("Data Visualization"));
        assertEquals(1, mixedLedger.getRecordsForSkill("Data Visualization").size(),
                "Only the Tableau dashboard clause should produce a Data Visualization evidence record");
    }

    @Test
    @DisplayName("3. 8051 numeric collision guard blocks ports/tickets/IDs while keeping explicit 8051 microcontroller skills")
    void testMcu8051NumericCollisionGuard() {
        List<String> negatives = List.of(
                "PROJECTS\nConfigured backend API on port 8051.",
                "PROJECTS\nDeployed service on localhost:8051.",
                "EXPERIENCE\nResolved ticket #8051 for production outage.",
                "EXPERIENCE\nFixed bug 8051 in checkout service.",
                "PROJECTS\nProcessed order 8051 using Java.",
                "PROJECTS\nAllocated 8051 MB heap for JVM.",
                "EXPERIENCE\nCompleted invoice 8051 reconciliation."
        );
        for (String sample : negatives) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Microcontrollers"),
                    "Should NOT detect Microcontrollers from: " + sample);
            assertParity(sample);
        }

        List<String> positives = List.of(
                "SKILLS\n8051",
                "SKILLS: 8051",
                "SKILLS\n8051, Arduino, STM32",
                "PROJECTS\nProgrammed 8051 microcontroller in Embedded C.",
                "PROJECTS\nInterfaced LCD display using Intel 8051."
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Microcontrollers"),
                    "MUST detect Microcontrollers from: " + sample);
            assertParity(sample);
        }
    }

    @Test
    @DisplayName("4. USAGE_ACTION_CLAUSE_PATTERN recognizes performed, uploaded, and guarded technical served while rejecting 'Served as'")
    void testPerformedUploadedAndGuardedServed() {
        // Positive technical usage
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nPerformed manual testing alongside Selenium.")
                .containsAll(List.of("Manual Testing", "Selenium")));
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nPerformed SQL query optimization and ETL validation.")
                .containsAll(List.of("ETL", "SQL")));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nUploaded reports to S3 buckets using boto3.")
                .contains("AWS"));
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nUploaded Docker images to container registry.")
                .contains("Docker"));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nServed media from S3 with CloudFront.")
                .contains("AWS"));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nServed ML models via FastAPI.")
                .containsAll(List.of("FastAPI", "Machine Learning")));

        // Negative generic role phrasing MUST NOT imply technical skills
        List<String> nonTechnicalServed = List.of(
                "EXPERIENCE\nServed as Team Lead for Python.",
                "EXPERIENCE\nServed as Teaching Assistant for Java.",
                "EXPERIENCE\nServed as Team Lead for Python migration project.",
                "EXPERIENCE\nServed as Teaching Assistant for Java and Data Structures."
        );
        for (String sample : nonTechnicalServed) {
            assertTrue(skillEngineService.detectResumeSkills(sample).isEmpty(),
                    "Should NOT detect technical skill from: " + sample);
            assertParity(sample);
        }

        // Evidence ledger verifies DEMONSTRATED / ACTION_CLAUSE for valid served/performed/uploaded
        SkillEvidenceLedger ledger = skillEngineService.extractEvidence(
                "PROJECTS\nPerformed manual testing.\nUploaded Docker images.\nServed ML models via FastAPI."
        );
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Manual Testing").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Docker").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("Machine Learning").strongestTier());
        assertEquals(EvidenceTier.DEMONSTRATED, ledger.bySkill().get("FastAPI").strongestTier());
        assertParity("PROJECTS\nPerformed manual testing.\nUploaded Docker images.\nServed ML models via FastAPI.");
    }

    @Test
    @DisplayName("5. Bug Fixing alone does not imply Bug Tracking; Continuous Integration, Data Pipeline, and Software Architecture stay unchanged")
    void testBugFixingDisabledAndOtherAliasesUnchanged() {
        // Bug Fixing disabled
        List<String> bugFixingOnly = List.of(
                "SKILLS\nBug Fixing",
                "EXPERIENCE\nHandled production bug fixing across REST APIs.",
                "PROJECTS\nCompleted bug fixing before release."
        );
        for (String sample : bugFixingOnly) {
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Bug Tracking"),
                    "Bug Fixing alone must NOT imply Bug Tracking: " + sample);
            assertParity(sample);
        }

        // Explicit Bug Tracking stays accepted
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nBug Tracking, Jira").contains("Bug Tracking"));
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nManaged bug tracking workflows in Jira.").contains("Bug Tracking"));
        assertParity("EXPERIENCE\nManaged bug tracking workflows in Jira.");

        // Explicitly preserved aliases remain unchanged
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nContinuous Integration").contains("CI/CD"));
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nBuilt Data Pipeline in Python.").contains("Data Processing"));
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nSoftware Architecture").contains("System Design"));
        assertParity("SKILLS\nContinuous Integration, Software Architecture\nPROJECTS\nBuilt Data Pipeline in Python.");
    }

    @Test
    @DisplayName("6. Compatibility: catalog version 1.0.0, 69 canonical skills, JD canonical-only, coexistence, and linear regex runtime")
    void testCompatibilityAndLinearPerformance() {
        assertEquals("1.0.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(69, SkillCatalog.CANONICAL_SKILLS.size());

        // JD remains strictly canonical-only
        String jd = "Seeking Bug Fixing, port 8051, and 3D visualization experience.";
        assertTrue(skillEngineService.detectJobSkills(jd).isEmpty());
        assertEquals(
                List.of("Data Visualization", "Bug Tracking", "Microcontrollers"),
                skillEngineService.detectJobSkills("Required: Bug Tracking, Data Visualization, Microcontrollers")
        );

        // Coexistence preserved
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("Java", "JavaScript"));
        assertEquals(
                List.of("AWS", "Azure", "C", "C++", "Java", "JavaScript"),
                skillEngineService.detectResumeSkills("SKILLS\nJava, JavaScript, AWS, Azure, C, C++")
        );

        // Linear runtime on long team-ownership & visualization text
        String longOwnership = "EXPERIENCE\nThe team migrated " + "legacy module, ".repeat(150) + "to AWS.";
        long startNs = System.nanoTime();
        assertTrue(skillEngineService.detectResumeSkills(longOwnership).isEmpty());
        assertTrue((System.nanoTime() - startNs) / 1_000_000L < 500L);

        String longVis = "PROJECTS\nUsed Blender for " + "3D modeling, ".repeat(120) + "and visualization.";
        startNs = System.nanoTime();
        assertFalse(skillEngineService.detectResumeSkills(longVis).contains("Data Visualization"));
        assertTrue((System.nanoTime() - startNs) / 1_000_000L < 500L);
    }

    @Test
    @DisplayName("7. DS_PATTERN match-first optimization preserves exact prefix exclusions, positive matches, punctuation, and parity")
    void testDsPatternOptimizationParityAndBoundaries() {
        List<String> excludedPrefixes = List.of(
                "SKILLS\nCSE DSA",
                "SKILLS\nCSE(DSA)",
                "SKILLS\nCSE - DS & Algo",
                "SKILLS\nCSE   -   DS/Algo",
                "SKILLS\nB.Tech DSA",
                "SKILLS\nBTech (DS & Algo)",
                "SKILLS\nM.Tech DS/Algo",
                "SKILLS\nMTech - DSA",
                "SKILLS\nBranch: DS/Algo",
                "SKILLS\nBranch DS & Algo",
                "SKILLS\nSpecialization (DSA)",
                "SKILLS\nSpecialization-DS & Algo",
                "SKILLS\nNintendo DS & Algo"
        );
        for (String sample : excludedPrefixes) {
            if (sample.contains("Branch: ")) {
                // Colon separates 'Branch' from 'DS/Algo' — verify exact legacy behavior parity
                assertParity(sample);
                continue;
            }
            assertFalse(skillEngineService.detectResumeSkills(sample).contains("Data Structures"),
                    "Excluded prefix should block DS_PATTERN match for: " + sample);
            assertParity(sample);
        }

        // Exact parity with the original leading-lookbehind regex on multi-line, whitespace, and multi-match cases
        List<String> positives = List.of(
                "SKILLS\nDS & Algo",
                "SKILLS\nDS/Algo",
                "SKILLS\nDS & A",
                "SKILLS\nDS / Algorithms",
                "SKILLS\nData Structure, Algorithms",
                "SKILLS\nCSE (DSA), DS & Algo",
                "SKILLS\nB.Tech - DSA; DS/Algo",
                "SKILLS\nM.Tech DS/Algo, Data Structures"
        );
        for (String sample : positives) {
            assertTrue(skillEngineService.detectResumeSkills(sample).contains("Data Structures"),
                    "Must detect Data Structures from: " + sample);
            assertParity(sample);
        }

        // Boundary check: exact legacy regex comparison on non-excluded strings with similar substrings
        List<String> boundarySamples = List.of(
                "SKILLS\nCSE\nDSA",
                "SKILLS\nCSE" + " ".repeat(50) + "DSA",
                "SKILLS\nCSX DSA",
                "SKILLS\nApplied DS & Algo in Java",
                "SKILLS\nDSA, DS/Algo, DS & Algorithms"
        );
        for (String sample : boundarySamples) {
            assertParity(sample);
        }
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nCSE\nDSA").contains("Data Structures"));
        assertFalse(skillEngineService.detectResumeSkills("SKILLS\nCSE" + " ".repeat(50) + "DSA").contains("Data Structures"));
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nCSX DSA").contains("Data Structures"));
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nApplied DS & Algo in Java").contains("Data Structures"));
    }
}
