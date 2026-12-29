package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillAnalysisResultDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class SkillEngineServiceTest {

    private SkillEngineService skillEngineService;

    @BeforeEach
    void setUp() {
        skillEngineService = new SkillEngineService();
    }

    @Test
    @DisplayName("1. Catalog integrity: Exactly 76 canonical skills and 72 alias mappings")
    void testCatalogIntegrity() {
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size(), "Catalog must contain exactly 76 canonical skills");
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size(), "Catalog must contain exactly 72 alias mappings");

        // Verify fallback for unmapped skills
        assertEquals(List.of("Microservices"), SkillCatalog.getAliasesForSkill("Microservices"));
        assertEquals(List.of("Linux"), SkillCatalog.getAliasesForSkill("Linux"));
        assertEquals(List.of("Networking"), SkillCatalog.getAliasesForSkill("Networking"));
        assertEquals(List.of("Excel"), SkillCatalog.getAliasesForSkill("Excel"));
    }

    @Test
    @DisplayName("2. All 76 canonical skills are recognized when present in resume text")
    void testAllCanonicalSkillsRecognition() {
        String allSkillsText = String.join(", ", SkillCatalog.CANONICAL_SKILLS);
        List<String> detected = skillEngineService.detectResumeSkills(allSkillsText);

        assertEquals(76, detected.size(), "Every canonical skill should be detected");
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            assertTrue(detected.contains(skill), "Expected skill: " + skill + " was not detected");
        }
    }

    @Test
    @DisplayName("3. Alias canonicalization: Aliases map to exact canonical names")
    void testAliasCanonicalization() {
        String resumeText = "Experienced with K8s, EC2, Spring, JS, React.js, Core Java, Python Programming, CPP, and Mongo DB.";
        List<String> detected = skillEngineService.detectResumeSkills(resumeText);

        assertTrue(detected.contains("Kubernetes"), "K8s should map to Kubernetes");
        assertTrue(detected.contains("AWS"), "EC2 should map to AWS");
        assertTrue(detected.contains("Spring Boot"), "Spring should map to Spring Boot");
        assertTrue(detected.contains("JavaScript"), "JS should map to JavaScript");
        assertTrue(detected.contains("React"), "React.js should map to React");
        assertTrue(detected.contains("Java"), "Core Java should map to Java");
        assertTrue(detected.contains("Python"), "Python Programming should map to Python");
        assertTrue(detected.contains("C++"), "CPP should map to C++");
        assertTrue(detected.contains("MongoDB"), "Mongo DB should map to MongoDB");

        // Ensure aliases themselves do not appear as detected skill names
        assertFalse(detected.contains("K8s"));
        assertFalse(detected.contains("EC2"));
        assertFalse(detected.contains("JS"));
        assertFalse(detected.contains("CPP"));
    }

    @Test
    @DisplayName("4. C and C++ regression tests matching Python V1.0 exact behavior")
    void testCAndCppRegressions() {
        // "C" -> C detected
        assertEquals(List.of("C"), skillEngineService.detectResumeSkills("Expert in C"));

        // "C programming" -> C detected
        assertEquals(List.of("C"), skillEngineService.detectResumeSkills("Experienced in C programming"));

        // "C Language" -> C detected
        assertEquals(List.of("C"), skillEngineService.detectResumeSkills("Course in C Language"));

        // "C++" -> C++ detected, C NOT detected
        assertEquals(List.of("C++"), skillEngineService.detectResumeSkills("Expert in C++"));

        // "C#" -> neither C nor C++ detected
        assertTrue(skillEngineService.detectResumeSkills("Developer using C# and .NET").isEmpty());

        // "C-level" -> C IS detected (exact Python V1.0 lookahead behavior)
        assertEquals(List.of("C"), skillEngineService.detectResumeSkills("Working with C-level executives"));

        // "COMPANY" -> neither detected
        assertTrue(skillEngineService.detectResumeSkills("Welcome to our COMPANY").isEmpty());

        // "CSE" -> neither detected
        assertTrue(skillEngineService.detectResumeSkills("Graduated from CSE department").isEmpty());
    }

    @Test
    @DisplayName("5. Important compatibility test: 'C C++ C# C-level CSE COMPANY'")
    void testExactCompatibilityString() {
        String testInput = "C C++ C# C-level CSE COMPANY";
        List<String> detected = skillEngineService.detectResumeSkills(testInput);

        assertEquals(List.of("C", "C++"), detected, "Must detect exactly ['C', 'C++'] preserving V1.0 parity");
    }

    @Test
    @DisplayName("6. Short skill boundary protection: No false positives inside larger words")
    void testShortSkillBoundaryProtection() {
        String text = "COMMUNICATION skills, REACTION times, ADJUST parameters, POWDER coating, SIEMENS automation.";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        // "Communication" is in catalog and should match "COMMUNICATION"
        assertTrue(detected.contains("Communication"));

        // Words containing short substrings must NOT trigger false positives
        assertFalse(detected.contains("React"), "REACTION must not trigger React");
        assertFalse(detected.contains("JavaScript"), "ADJUST must not trigger JS");
        assertFalse(detected.contains("Deep Learning"), "POWDER must not trigger DL");
        assertFalse(detected.contains("SIEM"), "SIEMENS must not trigger SIEM");
        assertFalse(detected.contains("C"), "COMMUNICATION must not trigger C");
    }

    @Test
    @DisplayName("7. Case-insensitive matching")
    void testCaseInsensitivity() {
        String text = "skilled in java, PYTHON, reACt, DoCKeR, and kuBERnetes";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertEquals(List.of("Docker", "Java", "Kubernetes", "Python", "React"), detected);
    }

    @Test
    @DisplayName("8. Duplicate prevention: Multiple aliases for the same skill yield only one entry")
    void testDuplicatePrevention() {
        String text = "Proficient in Java, Core Java, and Java SE.";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertEquals(1, detected.size());
        assertEquals("Java", detected.get(0));
    }

    @Test
    @DisplayName("9. Resume skills alphabetical ordering")
    void testResumeSkillsAlphabeticalSorting() {
        String text = "Spring Boot, Docker, AWS, Java, C++, Python";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertEquals(List.of("AWS", "C++", "Docker", "Java", "Python", "Spring Boot"), detected);
    }

    @Test
    @DisplayName("10. Job description skills detection preserves catalog order with BOTH_JD_AND_RESUME aliases")
    void testJobDescriptionSkillsCatalogOrder() {
        String jobDescription = "Looking for a developer with Python, Docker, Java, and AWS experience.";
        List<String> jobSkills = skillEngineService.detectJobSkills(jobDescription);

        // In catalog: Java (1), Python (2), Docker (19), AWS (22)
        assertEquals(List.of("Java", "Python", "Docker", "AWS"), jobSkills);
    }

    @Test
    @DisplayName("11. Matched and missing skills calculation preserving job skills order")
    void testMatchedAndMissingSkillsOrder() {
        List<String> jobSkills = List.of("Java", "Python", "Docker", "AWS", "Kubernetes");
        List<String> resumeSkills = List.of("AWS", "Java", "Kubernetes"); // Alphabetical

        List<String> matched = skillEngineService.calculateMatchedSkills(jobSkills, resumeSkills);
        List<String> missing = skillEngineService.calculateMissingSkills(jobSkills, resumeSkills);

        // Both preserve jobSkills ordering
        assertEquals(List.of("Java", "AWS", "Kubernetes"), matched);
        assertEquals(List.of("Python", "Docker"), missing);
    }

    @Test
    @DisplayName("12. Composite analyze method returns complete SkillAnalysisResultDto")
    void testCompositeAnalyze() {
        String resumeText = "Experienced Java Developer with Spring Boot, AWS, and MySQL skills.";
        String jobDescription = "Requirements: Java, Spring Boot, AWS, Docker, Kubernetes";

        SkillAnalysisResultDto result = skillEngineService.analyze(resumeText, jobDescription);

        assertNotNull(result);
        assertEquals(List.of("AWS", "Java", "MySQL", "Spring Boot"), result.getDetectedSkills());
        assertEquals(List.of("Java", "Spring Boot", "Docker", "Kubernetes", "AWS"), result.getJobSkills());
        assertEquals(List.of("Java", "Spring Boot", "AWS"), result.getMatchedSkills());
        assertEquals(List.of("Docker", "Kubernetes"), result.getMissingSkills());
    }

    @Test
    @DisplayName("13. Null and empty input safety")
    void testNullAndEmptySafety() {
        assertTrue(skillEngineService.detectResumeSkills(null).isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("   ").isEmpty());

        assertTrue(skillEngineService.detectJobSkills(null).isEmpty());
        assertTrue(skillEngineService.detectJobSkills("").isEmpty());

        assertTrue(skillEngineService.calculateMatchedSkills(null, null).isEmpty());
        assertTrue(skillEngineService.calculateMissingSkills(null, null).isEmpty());

        SkillAnalysisResultDto emptyResult = skillEngineService.analyze(null, null);
        assertNotNull(emptyResult);
        assertTrue(emptyResult.getDetectedSkills().isEmpty());
        assertTrue(emptyResult.getJobSkills().isEmpty());
    }

    @Test
    @DisplayName("14. Determinism: Repeated runs produce identical results")
    void testDeterminism() {
        String resume = "Python, PyTorch, Machine Learning, Docker, Git";
        String job = "Job: Python, TensorFlow, PyTorch, Docker, Kubernetes";

        SkillAnalysisResultDto r1 = skillEngineService.analyze(resume, job);
        SkillAnalysisResultDto r2 = skillEngineService.analyze(resume, job);

        assertEquals(r1.getDetectedSkills(), r2.getDetectedSkills());
        assertEquals(r1.getJobSkills(), r2.getJobSkills());
        assertEquals(r1.getMatchedSkills(), r2.getMatchedSkills());
        assertEquals(r1.getMissingSkills(), r2.getMissingSkills());
    }

    // ==========================================
    // Stage 5: Skill False-Positive Hardening Tests
    // ==========================================

    @Test
    @DisplayName("15. Synthetic Resume 4: Non-Programming 'C' false positive prevention (c/o, Grade C, bullet c)")
    void testSyntheticResume4FalsePositivePrevention() {
        String resume = "Robert Brown\n"
                + "EXPERIENCE\n"
                + "Address: c/o University Housing, Block 4\n"
                + "Candidate achieved Grade: C in General Chemistry\n"
                + "Key Milestones:\n"
                + "a) Completed orientation\n"
                + "b) Passed safety audit\n"
                + "c) Led team briefing\n"
                + "Equipped with USB-C and Type-C accessories";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        assertFalse(detected.contains("C"),
                "Must NOT detect 'C' programming language from c/o, Grade: C, or list item c)");
    }

    @Test
    @DisplayName("16. ML and DL false-positive prevention on units (ml, dl)")
    void testMlDlFalsePositivePrevention() {
        String text = "Measured 500 ml of solution into a 200 ml beaker. Download link: click to dl dataset.";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertFalse(detected.contains("Machine Learning"), "500 ml must NOT trigger Machine Learning");
        assertFalse(detected.contains("Deep Learning"), "dl must NOT trigger Deep Learning");
    }

    @Test
    @DisplayName("17. Legitimate uppercase ML, DL, and AI/ML detection in project descriptions")
    void testLegitimateMlDlDetection() {
        String text = "Projects:\n"
                + "- Fraud Detection Engine: Trained ML models and DL neural networks using PyTorch and Python.\n"
                + "- Computer Vision: Built real-time AI/ML pipelines for image classification.";

        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertTrue(detected.contains("Machine Learning"), "Must detect Machine Learning from 'ML' and 'AI/ML'");
        assertTrue(detected.contains("Deep Learning"), "Must detect Deep Learning from 'DL'");
        assertTrue(detected.contains("PyTorch"));
        assertTrue(detected.contains("Python"));
    }

    @Test
    @DisplayName("18. Legitimate C detection in project descriptions and skill listings")
    void testLegitimateCInProjectsAndSkills() {
        String text = "Built dual-axis controller using Arduino and Embedded C. Additional experience in C programming and C++.";
        List<String> detected = skillEngineService.detectResumeSkills(text);

        assertTrue(detected.contains("C"), "Must detect C programming");
        assertTrue(detected.contains("Embedded C"), "Must detect Embedded C");
        assertTrue(detected.contains("C++"), "Must detect C++");
    }

    @Test
    @DisplayName("19. Spring false positive prevention (Spring 2023, Spring semester) vs legitimate Spring detection")
    void testSpringDisambiguation() {
        String academicText = "Graduated in Spring 2023 after completing the Spring semester with honors. Attended Spring term.";
        List<String> academicDetected = skillEngineService.detectResumeSkills(academicText);
        assertFalse(academicDetected.contains("Spring Boot"),
                "Spring 2023 and Spring semester must NOT detect Spring Boot");

        String techText = "Backend developer proficient in Java, Spring, Hibernate, and REST APIs.";
        List<String> techDetected = skillEngineService.detectResumeSkills(techText);
        assertTrue(techDetected.contains("Spring Boot"), "Spring in tech stack list MUST detect Spring Boot");
    }

    @Test
    @DisplayName("20. Communication false positive prevention (ECE / Electronics & Communication) vs legitimate Communication")
    void testCommunicationDisambiguation() {
        String branchText = "B.Tech in Electronics & Communication Engineering from ABC College. Minor in Telecommunication.";
        List<String> branchDetected = skillEngineService.detectResumeSkills(branchText);
        assertFalse(branchDetected.contains("Communication"),
                "Electronics & Communication Engineering must NOT trigger Communication skill");

        String softSkillText = "Demonstrated strong written and verbal communication skills across cross-functional teams.";
        List<String> softSkillDetected = skillEngineService.detectResumeSkills(softSkillText);
        assertTrue(softSkillDetected.contains("Communication"),
                "Written and verbal communication must detect Communication");
    }

    @Test
    @DisplayName("21. C false positive prevention on addresses (Flat C, Block C, Sector C) and categories (Category C, Phase C)")
    void testCAddressAndCategoryPrevention() {
        String addressText = "Address: Flat C, Tower C, Sector C, Block C, Building C. Category C applicant in Phase C of trial, Level C cleared.";
        List<String> addressDetected = skillEngineService.detectResumeSkills(addressText);
        assertFalse(addressDetected.contains("C"),
                "Flat C, Block C, Sector C, Category C, Phase C must NOT detect C language");

        String progText = "Languages: C, C++, Python, Java.";
        List<String> progDetected = skillEngineService.detectResumeSkills(progText);
        assertTrue(progDetected.contains("C"), "C in languages list MUST detect C");
    }

    @Test
    @DisplayName("22. Broad alias disambiguation for Cloud, Torch, DS, and Swift")
    void testBroadAliasDisambiguation() {
        // Cloud: Point Cloud / Word Cloud must not detect Cloud Computing
        String nonCloudText = "Generated a 3D Point Cloud and visual Word Cloud for linguistic text analysis.";
        List<String> nonCloudDetected = skillEngineService.detectResumeSkills(nonCloudText);
        assertFalse(nonCloudDetected.contains("Cloud Computing"),
                "Point Cloud and Word Cloud must NOT trigger Cloud Computing");

        String cloudText = "Hands-on experience with Cloud Computing, Cloud Technologies, and AWS.";
        List<String> cloudDetected = skillEngineService.detectResumeSkills(cloudText);
        assertTrue(cloudDetected.contains("Cloud Computing"), "Cloud Technologies must trigger Cloud Computing");

        // Torch: generic torch must not trigger PyTorch
        String torchText = "Carried the Olympic torch during the university sports festival.";
        List<String> torchDetected = skillEngineService.detectResumeSkills(torchText);
        assertFalse(torchDetected.contains("PyTorch"), "Olympic torch must NOT trigger PyTorch");

        String pytorchText = "Built neural networks using PyTorch and TorchVision.";
        List<String> pytorchDetected = skillEngineService.detectResumeSkills(pytorchText);
        assertTrue(pytorchDetected.contains("PyTorch"), "PyTorch and TorchVision must trigger PyTorch");

        // DS: CSE (DS) must not trigger Data Structures
        String dsBranchText = "B.Tech in CSE (DS) from NIT Trichy.";
        List<String> dsBranchDetected = skillEngineService.detectResumeSkills(dsBranchText);
        assertFalse(dsBranchDetected.contains("Data Structures"), "CSE (DS) must NOT trigger Data Structures");

        String dsaText = "Strong problem solver in Data Structures and Algorithms with DS & Algo practice.";
        List<String> dsaDetected = skillEngineService.detectResumeSkills(dsaText);
        assertTrue(dsaDetected.contains("Data Structures"), "Data Structures must be detected");

        // Swift: SWIFT code/transfer must not trigger Swift
        String bankingText = "Processed international SWIFT transfer using SWIFT code.";
        List<String> bankingDetected = skillEngineService.detectResumeSkills(bankingText);
        assertFalse(bankingDetected.contains("Swift"), "SWIFT transfer/code must NOT trigger Swift");

        String iosText = "iOS developer experienced in Swift, SwiftUI, and Xcode.";
        List<String> iosDetected = skillEngineService.detectResumeSkills(iosText);
        assertTrue(iosDetected.contains("Swift"), "iOS Swift must be detected");
    }

    // ==========================================
    // Contextual Evidence and False-Positive Prevention Tests
    // ==========================================

    @Test
    @DisplayName("23. 'Other Interests' lines are excluded from skill detection")
    void testOtherInterestsExcludedFromSkills() {
        String resume = "SKILLS\n"
                + "Programming Languages: Java, Python, SQL\n"
                + "Databases: PostgreSQL\n"
                + "Other Interests: Software Development | Artificial Intelligence and Machine Learning\n"
                + "Interests & Hobbies: Listening to Music | Playing Piano";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        assertTrue(detected.contains("Java"));
        assertTrue(detected.contains("Python"));
        assertTrue(detected.contains("SQL"));
        assertTrue(detected.contains("PostgreSQL") || detected.contains("SQL"));
        assertFalse(detected.contains("Machine Learning"),
                "Machine Learning in 'Other Interests' must NOT be detected");
    }

    @Test
    @DisplayName("24. Certifications and Education sections are excluded from general skill detection")
    void testCertificationsAndEducationExcludedFromSkills() {
        String resume = "EDUCATION\n"
                + "B.Tech in Computer Science Engineering, Indian Institute of Technology\n"
                + "Grade: C in Chemistry\n\n"
                + "CERTIFICATIONS\n"
                + "Certification on Introduction to Generative AI Studio - Simplilearn, 2025\n"
                + "Coursera Course: Foundations of Machine Learning\n\n"
                + "PROJECTS\n"
                + "Portfolio Website\n"
                + "Technologies: React, CSS, HTML";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        assertTrue(detected.contains("React"));
        assertTrue(detected.contains("CSS"));
        assertTrue(detected.contains("HTML"));
        assertFalse(detected.contains("Machine Learning"),
                "Course title in Certifications must NOT be detected as a skill");
        assertFalse(detected.contains("Generative AI"), "Cert title must NOT be detected as a skill");
    }

    @Test
    @DisplayName("25. Legitimate skill detection in explicit skills section vs project tech stack")
    void testLegitimateSkillsDetectionContexts() {
        // Explicit SKILLS section: Machine Learning is declared as a skill
        String resumeWithSkillsSection = "SKILLS\n"
                + "Technical Competencies: Machine Learning, Deep Learning, Python, PyTorch";

        List<String> detected1 = skillEngineService.detectResumeSkills(resumeWithSkillsSection);
        assertTrue(detected1.contains("Machine Learning"));
        assertTrue(detected1.contains("Deep Learning"));
        assertTrue(detected1.contains("Python"));
        assertTrue(detected1.contains("PyTorch"));

        // Explicit Tech Stack line in PROJECTS
        String resumeWithTechStack = "PROJECTS\n"
                + "Predictive Modeling Engine\n"
                + "Tech Stack: Machine Learning, Python, FastAPI\n"
                + "Trained classification models on customer telemetry.";

        List<String> detected2 = skillEngineService.detectResumeSkills(resumeWithTechStack);
        assertTrue(detected2.contains("Machine Learning"));
        assertTrue(detected2.contains("Python"));
        assertTrue(detected2.contains("FastAPI"));
    }

    @Test
    @DisplayName("26. Incidental mentions (interested in learning, seminar, workshop, hobby) are NOT detected as skills")
    void testIncidentalMentionsNotDetectedAsSkills() {
        String resume = "SUMMARY\n"
                + "Software engineer proficient in Java and SQL. Interested in learning Python.\n"
                + "Interested in learning Docker, and built REST APIs using Spring Boot.\n\n"
                + "EXPERIENCE\n"
                + "Developer Intern\n"
                + "• Attended a seminar on AWS cloud architecture.\n"
                + "• Participated in a workshop on Docker and Kubernetes.\n"
                + "• Maintained MySQL databases and Git-based CI/CD workflows.\n\n"
                + "SKILLS\n"
                + "Languages: Java\n"
                + "Hobby: Machine Learning\n"
                + "Exposure to TensorFlow concepts";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        // Legitimate demonstrated skills MUST be detected
        assertTrue(detected.contains("Java"));
        assertTrue(detected.contains("SQL"));
        assertTrue(detected.contains("Spring Boot"));
        assertTrue(detected.contains("REST API"));
        assertTrue(detected.contains("MySQL"));
        assertTrue(detected.contains("Git"));
        assertTrue(detected.contains("CI/CD"));

        // Incidental mentions MUST NOT be detected
        assertFalse(detected.contains("Python"), "'Interested in learning Python' must NOT become a skill");
        assertFalse(detected.contains("AWS"), "'Attended a seminar on AWS' must NOT become a skill");
        assertFalse(detected.contains("Docker"), "'Participated in a workshop on Docker' must NOT become a skill");
        assertFalse(detected.contains("Kubernetes"), "'workshop on Kubernetes' must NOT become a skill");
        assertFalse(detected.contains("Machine Learning"), "'Hobby: Machine Learning' must NOT become a skill");
        assertFalse(detected.contains("TensorFlow"), "'Exposure to TensorFlow' must NOT become a skill");
    }

    @Test
    @DisplayName("27. Legitimate skill evidence collected independently from Skills, Projects, Experience, Summary, and Education coursework")
    void testSkillEvidencePerSection() {
        assertTrue(skillEngineService.detectResumeSkills("SKILLS\nJava").contains("Java"));
        assertTrue(skillEngineService
                .detectResumeSkills("PROJECTS\nInventory App\nBuilt REST APIs using Spring Boot and React.")
                .containsAll(List.of("REST API", "Spring Boot", "React")));
        assertTrue(skillEngineService
                .detectResumeSkills("EXPERIENCE\nBackend Intern\n• Maintained MySQL databases and Git workflows.")
                .containsAll(List.of("MySQL", "Git")));
        assertTrue(skillEngineService.detectResumeSkills("SUMMARY\nExperienced with Docker and Kubernetes.")
                .containsAll(List.of("Docker", "Kubernetes")));
        assertTrue(skillEngineService
                .detectResumeSkills("EDUCATION\nB.Tech in Computer Science\nRelevant Coursework: Data Structures, SQL")
                .containsAll(List.of("Data Structures", "SQL")));
    }

    @Test
    @DisplayName("28. Inline hobby phrase does not leak into detected skills")
    void testInlineHobbyPhraseExcluded() {
        String text = "SKILLS\nJava, SQL\nMy hobbies include Python and React scripting.";
        List<String> detected = skillEngineService.detectResumeSkills(text);
        assertTrue(detected.contains("Java"));
        assertTrue(detected.contains("SQL"));
        assertFalse(detected.contains("Python"));
        assertFalse(detected.contains("React"));
    }

    @Test
    @DisplayName("29. Extended incidental phrases are excluded without stripping genuine evidence on the same sentence")
    void testExtendedIncidentalPhrasesAndMixedSentences() {
        String resume = "SUMMARY\n"
                + "Seeking a role involving Machine Learning.\n"
                + "With a passion for Python.\n"
                + "With an interest in AWS.\n"
                + "Currently learning Python.\n"
                + "Planning to learn AWS.\n"
                + "Passionate about Machine Learning.\n"
                + "Familiar with Docker.\n"
                + "Watched a webinar on React.\n"
                + "Took a course in Python.\n"
                + "Completed a seminar on AWS.\n"
                + "Exposure to AWS, proficient in Java and Spring Boot.\n"
                + "Interested in learning Docker, but developed applications using Spring Boot.\n\n"
                + "EXPERIENCE\n"
                + "Software Engineer\n"
                + "• Attended a workshop on Docker and built REST APIs.";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        assertTrue(detected.contains("Java"), "Java must survive mixed incidental sentence");
        assertTrue(detected.contains("Spring Boot"), "Spring Boot must survive mixed incidental sentence");
        assertTrue(detected.contains("REST API"), "REST API must survive 'workshop on Docker and built REST APIs'");

        assertFalse(detected.contains("Python"), "Incidental Python mentions must NOT be detected");
        assertFalse(detected.contains("AWS"), "Incidental AWS mentions must NOT be detected");
        assertFalse(detected.contains("Docker"), "Incidental Docker mentions must NOT be detected");
        assertFalse(detected.contains("Machine Learning"), "Seeking/passionate Machine Learning must NOT be detected");
        assertFalse(detected.contains("React"), "Watched webinar on React must NOT be detected");
    }

    @Test
    @DisplayName("30. Natural project/experience phrasing supported while generic metadata and header prose are excluded")
    void testNaturalProjectPhasingAndMetadataFiltering() {
        String resume = "Alex Rivera\n"
                + "Seeking a role involving Machine Learning and Cloud Computing.\n\n"
                + "PROJECTS\n"
                + "Order API: Java, Spring Boot\n"
                + "Frontend Portal | Cloud Team | 2024\n"
                + "Analytics Tool (AWS Workshop)\n"
                + "Internal Dashboard (C level)\n"
                + "Duration: 6 months (Kubernetes)\n"
                + "• Worked on React frontend.\n"
                + "• Developed a REST API using Spring Boot.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science\n"
                + "Specialization: Machine Learning\n"
                + "Courses: Foundations of Deep Learning\n"
                + "Relevant Coursework: Data Structures, SQL";

        List<String> detected = skillEngineService.detectResumeSkills(resume);

        // Genuine evidence
        assertTrue(detected.contains("Java"));
        assertTrue(detected.contains("Spring Boot"));
        assertTrue(detected.contains("React"));
        assertTrue(detected.contains("REST API"));
        assertTrue(detected.contains("Data Structures"));
        assertTrue(detected.contains("SQL"));

        // Non-evidence metadata, header prose, and unpracticed education labels
        assertFalse(detected.contains("Machine Learning"), "Header seeking / Specialization must NOT be detected");
        assertFalse(detected.contains("Cloud Computing"), "Header seeking / Cloud Team must NOT be detected");
        assertFalse(detected.contains("AWS"), "AWS Workshop parenthetical must NOT be detected");
        assertFalse(detected.contains("C"), "C level parenthetical must NOT be detected");
        assertFalse(detected.contains("Kubernetes"), "Duration metadata line must NOT be detected");
        assertFalse(detected.contains("Deep Learning"), "Courses: title must NOT be detected as demonstrated skill");
    }

    @Test
    @DisplayName("31. Unstructured resume fallback excludes incidental/course/seeking prose while preserving demonstrated skills")
    void testUnstructuredResumeConservativeEvidence() {
        String unstructured = "Interested in learning Python.\n"
                + "Completed a course in Machine Learning.\n"
                + "Seeking a role involving AWS.\n"
                + "Read an article on Docker and Kubernetes.\n"
                + "Developed REST APIs using Spring Boot.\n"
                + "Built a React frontend.\n"
                + "Tech Stack: MySQL, Git";

        List<String> detected = skillEngineService.detectResumeSkills(unstructured);

        assertTrue(detected.contains("REST API"), "Developed REST APIs must be detected");
        assertTrue(detected.contains("Spring Boot"), "using Spring Boot must be detected");
        assertTrue(detected.contains("React"), "Built a React frontend must be detected");
        assertTrue(detected.contains("MySQL"), "Labeled Tech Stack must be detected");
        assertTrue(detected.contains("Git"), "Labeled Tech Stack must be detected");

        assertFalse(detected.contains("Python"), "'Interested in learning Python.' must NOT be detected");
        assertFalse(detected.contains("Machine Learning"),
                "'Completed a course in Machine Learning.' must NOT be detected");
        assertFalse(detected.contains("AWS"), "'Seeking a role involving AWS.' must NOT be detected");
        assertFalse(detected.contains("Docker"), "Arbitrary prose must NOT be detected");
        assertFalse(detected.contains("Kubernetes"), "Arbitrary prose must NOT be detected");
    }

    @Test
    @DisplayName("32. Dotted technology names preserved in action clauses without breaking sentence boundaries")
    void testDottedTechnologyNamesInActionClauses() {
        List<String> nodeAndJs = skillEngineService.detectResumeSkills(
                "PROJECTS\nBuilt a project using Node.js and JavaScript."
        );
        assertEquals(List.of("JavaScript", "Node.js"), nodeAndJs);

        List<String> reactJs = skillEngineService.detectResumeSkills(
                "PROJECTS\nDeveloped a frontend using React.js."
        );
        assertEquals(List.of("React"), reactJs);
        assertFalse(reactJs.contains("JavaScript"), "React.js must not auto-match JavaScript");

        List<String> nextJs = skillEngineService.detectResumeSkills(
                "PROJECTS\nImplemented an application using Next.js."
        );
        assertFalse(nextJs.contains("JavaScript"), "Next.js must not auto-match JavaScript");

        List<String> vueJs = skillEngineService.detectResumeSkills(
                "PROJECTS\nUsed Vue.js for frontend development."
        );
        assertFalse(vueJs.contains("JavaScript"), "Vue.js must not auto-match JavaScript");

        // Multiple sentences containing dotted tech names
        List<String> multiSentence = skillEngineService.detectResumeSkills(
                "PROJECTS\nBuilt backend APIs using Node.js. Deployed services with Docker and React.js."
        );
        assertEquals(List.of("Docker", "Node.js", "React"), multiSentence);

        // Ordinary sentence-ending period still terminates clause
        List<String> boundary = skillEngineService.detectResumeSkills(
                "PROJECTS\nBuilt REST APIs. Learned AWS later."
        );
        assertEquals(List.of("REST API"), boundary);

        // Decimal numbers and abbreviations preserved
        List<String> decimalsAndAbbr = skillEngineService.detectResumeSkills(
                "PROJECTS\nReleased v2.0 API using Python 3.11 and FastAPI for U.S. enterprise teams using Java."
        );
        assertEquals(List.of("FastAPI", "Java", "Python"), decimalsAndAbbr);

        // Incidental dotted tech mentions stripped cleanly without leaking trailing text
        List<String> incidentalDotted = skillEngineService.detectResumeSkills(
                "SUMMARY\nInterested in learning React.js and Docker."
        );
        assertTrue(incidentalDotted.isEmpty(), "Incidental dotted tech clause must be stripped completely");
    }

    @Test
    @DisplayName("33. Keywords: lines excluded outside SKILLS while legitimate SKILLS & project lines remain valid")
    void testKeywordsLineExclusionAndLegitimateSkillsPreserved() {
        assertTrue(skillEngineService.detectResumeSkills("Keywords: Java, Docker, AWS").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("PROJECTS\nKeywords: Java, Docker, AWS").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nKeywords: Java, Docker, AWS").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("Keyword: Python, React").isEmpty());

        // Header line before a recognized section
        String headerResume = "Alex Doe\nKeywords: Java, Docker, AWS\n\nSKILLS\nTechnical Skills: Java, Python";
        assertEquals(List.of("Java", "Python"), skillEngineService.detectResumeSkills(headerResume));

        // Legitimate SKILLS section entries preserved (Option 1)
        assertEquals(List.of("Java", "Python"), skillEngineService.detectResumeSkills("SKILLS\nTechnical Skills: Java, Python"));
        assertEquals(List.of("AWS", "Docker", "Java"), skillEngineService.detectResumeSkills("SKILLS\nSkills: Java, Docker, AWS"));

        // Genuine project description using the same technologies
        assertEquals(
                List.of("AWS", "Docker", "Java"),
                skillEngineService.detectResumeSkills("PROJECTS\nDeveloped backend services using Java, Docker, and AWS.")
        );
    }

    @Test
    @DisplayName("34. Dot-preserving clause regex completes rapidly on long malformed input (no ReDoS)")
    void testClauseRegexLinearPerformance() {
        String longDotted = "PROJECTS\nBuilt service using " + "Node.js, ".repeat(200) + "and Java.";
        long startNs = System.nanoTime();
        List<String> detected = skillEngineService.detectResumeSkills(longDotted);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertTrue(detected.contains("Node.js"));
        assertTrue(detected.contains("Java"));
        assertTrue(elapsedMs < 500L, "Clause regex should stay fast (<500ms), took " + elapsedMs + "ms");
    }

    @Test
    @DisplayName("35. Phase 3.4c-3 ownership guards exclude org/team attribution while keeping personal & collaborative work")
    void testOwnershipGuardsAndPersonalContributions() {
        // Problematic org/team-owned statements MUST NOT count as demonstrated skills
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nOur company migrated its infrastructure to AWS.").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nCollaborated with a team managing Azure.").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills(
                "PROJECTS\nWorked on a project where the team used MongoDB; my responsibility was frontend."
        ).isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nThe organization uses Java and Spring Boot.").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nThe organization deployed services using Java and Spring Boot.").isEmpty());
        assertTrue(skillEngineService.detectResumeSkills("EXPERIENCE\nWorked alongside developers using React.").isEmpty());

        // Legitimate personal & collaborative contributions MUST remain detected
        assertEquals(List.of("Java"), skillEngineService.detectResumeSkills("EXPERIENCE\nI developed a backend using Java."));
        assertEquals(List.of("AWS"), skillEngineService.detectResumeSkills("PROJECTS\nBuilt a project using AWS EC2."));
        assertEquals(List.of("MongoDB"), skillEngineService.detectResumeSkills("PROJECTS\nImplemented MongoDB integration."));
        assertEquals(List.of("React"), skillEngineService.detectResumeSkills("PROJECTS\nContributed to developing a React application."));
        assertEquals(List.of("Docker"), skillEngineService.detectResumeSkills("EXPERIENCE\nPersonally configured Docker containers."));
        assertEquals(List.of("React"), skillEngineService.detectResumeSkills("PROJECTS\nWorked with a team to build a React application."));

        // Rule 3 disabled: passive-voice achievements remain detected
        assertEquals(List.of("Docker"), skillEngineService.detectResumeSkills("EXPERIENCE\nServices were deployed using Docker."));

        // Contrast clauses preserve personal side while excluding team side
        assertEquals(
                List.of("Docker", "REST API", "Spring Boot"),
                skillEngineService.detectResumeSkills(
                        "PROJECTS\nWorked on a project where the team used MongoDB; I developed REST APIs using Spring Boot and Docker."
                )
        );
        assertEquals(
                List.of("AWS", "Docker"),
                skillEngineService.detectResumeSkills(
                        "EXPERIENCE\nThe team managed Azure, but I personally configured Docker and AWS EC2."
                )
        );

        // Explicit SKILLS section is never suppressed
        assertEquals(
                List.of("AWS", "Azure", "Java"),
                skillEngineService.detectResumeSkills("EXPERIENCE\nOur company migrated to AWS.\n\nSKILLS\nAWS, Azure, Java")
        );

        // Independent personal evidence elsewhere in same resume preserves skill
        String mixedResume = "EXPERIENCE\n"
                + "• Our company migrated its infrastructure to AWS.\n"
                + "• Worked alongside developers using React.\n\n"
                + "PROJECTS\n"
                + "• Built a project using AWS EC2 and contributed to developing a React application.";
        assertEquals(List.of("AWS", "React"), skillEngineService.detectResumeSkills(mixedResume));
    }

    @Test
    @DisplayName("36. Ownership regex stays linear on long input (no ReDoS)")
    void testOwnershipRegexLinearPerformance() {
        String longText = "EXPERIENCE\nOur company migrated " + "legacy service, ".repeat(150) + "to AWS.";
        long startNs = System.nanoTime();
        List<String> detected = skillEngineService.detectResumeSkills(longText);
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        assertTrue(detected.isEmpty());
        assertTrue(elapsedMs < 500L, "Ownership regex should stay fast (<500ms), took " + elapsedMs + "ms");
    }
}
