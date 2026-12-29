package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.catalog.SkillExclusionRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Deterministic tests verifying Phase 3.4b distinct-technology alias-conflict safeguards
 * and confirming simultaneous legitimate skill possession is never suppressed.
 * <p>
 * Note: Synthetic pair checks validate deterministic alias boundaries only and do not
 * claim proof of real-world resume parsing accuracy across arbitrary layouts.
 */
class DistinctTechnologyConflictTest {

    private SkillEngineService skillEngineService;

    @BeforeEach
    void setUp() {
        skillEngineService = new SkillEngineService();
    }

    @Test
    @DisplayName("1. Java must not match JavaScript variants (case, hyphen, space, slash)")
    void testJavaDoesNotMatchJavaScriptVariants() {
        for (String input : List.of(
                "SKILLS\nJavaScript",
                "SKILLS\njavascript",
                "SKILLS\nJava-Script",
                "SKILLS\njava-script",
                "SKILLS\nJava Script",
                "SKILLS\nJava/Script",
                "SKILLS\nJS, ECMAScript"
        )) {
            List<String> detected = skillEngineService.detectResumeSkills(input);
            assertFalse(detected.contains("Java"), "Input must NOT falsely detect Java: " + input);
        }

        // Job description side as well
        assertFalse(skillEngineService.detectJobSkills("Required: JavaScript").contains("Java"));
        assertFalse(skillEngineService.detectJobSkills("Required: Java-Script").contains("Java"));
        assertFalse(skillEngineService.detectJobSkills("Required: Java Script").contains("Java"));
    }

    @Test
    @DisplayName("2. Dotted .js framework names must not falsely match standalone JavaScript via JS alias")
    void testDottedJsFrameworksDoNotFalselyTriggerJavaScript() {
        assertEquals(List.of("React"), skillEngineService.detectResumeSkills("SKILLS\nReact.js"));
        assertEquals(List.of("Node.js"), skillEngineService.detectResumeSkills("SKILLS\nNode.js"));
        assertEquals(
                List.of("Express.js", "Next.js", "Vue.js"),
                skillEngineService.detectResumeSkills("SKILLS\nVue.js, Next.js, Express.js")
        );
        assertEquals(List.of("React"), skillEngineService.detectResumeSkills("SKILLS\nreact.JS"));

        // Explicit developer-phrase regressions (conservative .js suffix safeguard)
        List<String> nodeDev = skillEngineService.detectResumeSkills("SKILLS\nNode.js developer");
        assertEquals(List.of("Node.js"), nodeDev);
        assertFalse(nodeDev.contains("JavaScript"), "Node.js developer must not auto-match JavaScript");

        List<String> reactDev = skillEngineService.detectResumeSkills("SKILLS\nReact.js developer");
        assertEquals(List.of("React"), reactDev);
        assertFalse(reactDev.contains("JavaScript"), "React.js developer must not auto-match JavaScript");

        List<String> vueDev = skillEngineService.detectResumeSkills("SKILLS\nVue.js developer");
        assertFalse(vueDev.contains("JavaScript"), "Vue.js developer must not auto-match JavaScript");

        // Positive JavaScript & standalone JS regressions
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJavaScript developer"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJS"));
        assertEquals(List.of("HTML", "JavaScript"), skillEngineService.detectResumeSkills("SKILLS\n(JS), HTML"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJS/CSS").stream()
                .filter("JavaScript"::equals).toList());
        assertEquals(List.of("JavaScript", "React"), skillEngineService.detectResumeSkills("SKILLS\nReact.js, JS"));

        // Coexistence: Node.js + JavaScript together still detects both
        List<String> nodeAndJs = skillEngineService.detectResumeSkills("SKILLS\nNode.js, JavaScript");
        assertEquals(List.of("JavaScript", "Node.js"), nodeAndJs);
        assertEquals(
                List.of("JavaScript", "Node.js"),
                skillEngineService.detectResumeSkills("PROJECTS\nTech Stack: Node.js, JavaScript")
        );
    }

    @Test
    @DisplayName("3. C must not match C++, C#, Objective-C, or Objective C")
    void testCDoesNotCrossMatchOtherCLanguages() {
        assertEquals(List.of("C++"), skillEngineService.detectResumeSkills("SKILLS\nC++"));
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nC#").isEmpty());
        assertEquals(List.of("Objective-C"), skillEngineService.detectResumeSkills("SKILLS\nObjective-C"));
        assertEquals(List.of("Objective-C"), skillEngineService.detectResumeSkills("SKILLS\nObjective C"));
        assertEquals(List.of("Objective-C"), skillEngineService.detectResumeSkills("SKILLS\nobjective-c"));

        assertFalse(skillEngineService.detectJobSkills("Looking for Objective-C developer").contains("C"));
        assertFalse(skillEngineService.detectJobSkills("Looking for C++ and C# developer").contains("C"));

        // Legitimate Embedded C + C regression preserved verbatim
        List<String> embedded = skillEngineService.detectResumeSkills("SKILLS\nEmbedded C");
        assertTrue(embedded.contains("Embedded C"));
        assertTrue(embedded.contains("C"), "Preserves existing V2.0 parity for Embedded C");
    }

    @Test
    @DisplayName("4. Cloud, frontend, and database distinct technologies never cross-match")
    void testCloudFrontendDatabaseDistinctness() {
        assertEquals(List.of("Azure"), skillEngineService.detectResumeSkills("SKILLS\nAzure"));
        assertEquals(List.of("Azure"), skillEngineService.detectResumeSkills("SKILLS\nMicrosoft Azure"));
        assertEquals(List.of("GCP"), skillEngineService.detectResumeSkills("SKILLS\nGCP, Google Cloud Platform"));
        assertEquals(List.of("AWS"), skillEngineService.detectResumeSkills("SKILLS\nAWS, Amazon Web Services"));

        assertEquals(List.of("Vue.js"), skillEngineService.detectResumeSkills("SKILLS\nAngular, Vue.js"));
        assertEquals(List.of("React"), skillEngineService.detectResumeSkills("SKILLS\nReact"));

        assertEquals(List.of("MongoDB"), skillEngineService.detectResumeSkills("SKILLS\nMongoDB"));
        assertEquals(List.of("PostgreSQL"), skillEngineService.detectResumeSkills("SKILLS\nPostgreSQL"));
        assertEquals(List.of("MySQL"), skillEngineService.detectResumeSkills("SKILLS\nMySQL"));
        assertFalse(skillEngineService.detectResumeSkills("SKILLS\nMySQL").contains("MongoDB"));
    }

    @Test
    @DisplayName("5. Genuine simultaneous skill possession is never suppressed")
    void testSimultaneousSkillCoexistence() {
        String resume = "SKILLS\n"
                + "Languages: Java, JavaScript, C, C++, Objective-C, Python\n"
                + "Cloud: AWS, Azure\n"
                + "Frontend: React, HTML, CSS\n"
                + "Databases: MySQL, MongoDB, SQL";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        assertTrue(detected.containsAll(List.of(
                "AWS", "Azure", "C", "C++", "CSS", "HTML",
                "Java", "JavaScript", "MongoDB", "MySQL",
                "Objective-C", "Python", "React", "SQL"
        )), "All distinct skills legitimately listed together must coexist: " + detected);

        // Verify registry confirms they are distinct technologies, not suppressed from coexistence
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("Java", "JavaScript"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("AWS", "Azure"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("MySQL", "MongoDB"));
        assertTrue(SkillExclusionRegistry.areDistinctTechnologies("C", "C++"));

        // Job description coexistence
        List<String> jobSkills = skillEngineService.detectJobSkills("Required: Java, JavaScript, AWS, Azure, C, C++");
        assertTrue(jobSkills.containsAll(List.of("Java", "C", "C++", "JavaScript", "AWS", "Azure")));
    }

    @Test
    @DisplayName("6. Distinct-technology pairs from validation benchmark do not cross-trigger catalog skills")
    void testValidationDistinctPairsSmokeCheck() {
        assertEquals(List.of("Java"), skillEngineService.detectResumeSkills("SKILLS\nJava backend development"));
        assertEquals(List.of("JavaScript"), skillEngineService.detectResumeSkills("SKILLS\nJavaScript frontend development"));
        assertEquals(List.of("AWS"), skillEngineService.detectResumeSkills("SKILLS\nAWS cloud services"));
        assertEquals(List.of("Azure"), skillEngineService.detectResumeSkills("SKILLS\nAzure cloud services"));
        assertEquals(List.of("MySQL"), skillEngineService.detectResumeSkills("SKILLS\nMySQL"));
        assertEquals(List.of("MongoDB"), skillEngineService.detectResumeSkills("SKILLS\nMongoDB"));
    }

    @Test
    @DisplayName("7. Catalog alias parity remains unchanged (Phase 3.6 additive expansion; legacy aliases preserved)")
    void testCatalogParityUnchanged() {
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
        assertTrue(SkillCatalog.getAliasesForSkill("Spring Boot").contains("Spring"));
        assertTrue(SkillCatalog.getAliasesForSkill("Git").contains("GitHub"));
        assertTrue(SkillCatalog.getAliasesForSkill("Manual Testing").contains("Software Testing"));
        assertTrue(SkillCatalog.getAliasesForSkill("iOS Development").contains("iOS"));
    }
}
