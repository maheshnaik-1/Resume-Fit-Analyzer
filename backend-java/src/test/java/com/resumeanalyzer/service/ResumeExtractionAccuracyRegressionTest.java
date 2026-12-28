package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.ResumeSummaryDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

public class ResumeExtractionAccuracyRegressionTest {

    private ResumeSectionParserService parserService;
    private SkillEngineService skillEngineService;
    private AtsScoringService atsScoringService;

    @BeforeEach
    void setUp() {
        parserService = new ResumeSectionParserService();
        skillEngineService = new SkillEngineService();
        atsScoringService = new AtsScoringService();
    }

    // ==========================================
    // Synthetic Resume 1: Commerce Graduate with No Projects & No Certifications
    // ==========================================
    @Test
    @DisplayName("Synthetic Resume 1: Commerce graduate, no CS bias, no fabricated projects/certs, accurate scoring")
    void testSyntheticResume1Commerce() {
        String resume = "John Doe | john@example.com\n"
                + "EDUCATION\n"
                + "Bachelor of Commerce (B.Com) in Accounting & Finance\n"
                + "University of Mumbai (2020 - 2023)\n\n"
                + "SKILLS\n"
                + "Financial Analysis, Excel, Accounting\n\n"
                + "SUMMARY\n"
                + "Passionate about auditing, financial reporting, and tax planning.";

        // 1. Section Segmentation
        Map<String, String> sections = parserService.segmentSections(resume);
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_SKILLS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_SUMMARY));
        assertFalse(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
        assertFalse(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));

        // 2. Education Extraction
        List<String> edu = parserService.extractEducation(resume);
        assertEquals(1, edu.size(), "Degree entry must be combined coherently");
        assertTrue(edu.get(0).contains("B.Com"), "Degree must be B.Com");
        assertTrue(edu.get(0).contains("Accounting & Finance"), "Branch must be Accounting & Finance");
        assertTrue(edu.get(0).contains("University of Mumbai"), "Institution must be University of Mumbai");
        assertTrue(edu.get(0).contains("2020 - 2023"), "Years must be 2020 - 2023");
        assertFalse(edu.contains("2020 - 2023"), "Years must not be separate entries");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Computer Science")), "Must NOT infer Computer Science");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Information Technology")), "Must NOT infer IT");

        // 3. Projects Extraction
        List<String> projects = parserService.extractProjects(resume);
        assertNotNull(projects);
        assertTrue(projects.isEmpty(), "Zero projects must be returned when Projects section is absent");

        // 4. Certifications Extraction
        List<String> certs = parserService.extractCertifications(resume);
        assertNotNull(certs);
        assertTrue(certs.isEmpty(), "Zero certifications must be returned when section is absent");

        // 5. Skills Detection
        List<String> skills = skillEngineService.detectResumeSkills(resume);
        assertTrue(skills.contains("Excel"), "Excel must be detected");

        // 6. ATS Sub-scores Alignment
        assertEquals(0, atsScoringService.calculateProjectsScore(projects.size()), "Project score must be 0% for 0 projects");
        assertEquals(0, atsScoringService.calculateCertificationScore(certs), "Certification score must be 0% for 0 certs");
        assertEquals(100, atsScoringService.calculateEducationScore(edu), "Education score must be 100%");
    }

    // ==========================================
    // Synthetic Resume 2: Mechanical Engineer with 3 Projects & Autodesk Certification
    // ==========================================
    @Test
    @DisplayName("Synthetic Resume 2: Mechanical engineer, 3 distinct project titles, Autodesk cert, Embedded C detection")
    void testSyntheticResume2Mechanical() {
        String resume = "Jane Smith | jane@example.com\n"
                + "EDUCATION\n"
                + "B.Tech in Mechanical Engineering, IIT Delhi, 2019 - 2023\n\n"
                + "CERTIFICATIONS\n"
                + "Autodesk Certified Professional: Revit for Mechanical Design (Autodesk, 2023)\n\n"
                + "PROJECTS\n"
                + "1. Automated CNC Milling System\n"
                + "Built a dual-axis milling controller using Arduino and Embedded C.\n"
                + "2. Heat Exchanger Thermal Optimization\n"
                + "Simulated turbulent flow in ANSYS Fluent and automated data logging in Python.\n"
                + "3. Solar Tracking Photovoltaic Array\n"
                + "Designed dual-axis solar tracker with real-time irradiance monitoring.\n\n"
                + "SKILLS\n"
                + "Python, Embedded C, CAD, SolidWorks, Thermodynamics";

        // 1. Education Extraction
        List<String> edu = parserService.extractEducation(resume);
        assertEquals(1, edu.size(), "Degree entry must be combined coherently");
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Mechanical Engineering"));
        assertTrue(edu.get(0).contains("IIT Delhi"));
        assertTrue(edu.get(0).contains("2019 - 2023"));
        assertFalse(edu.contains("2019 - 2023"), "Years must not be separate entries");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Computer Science")));

        // 2. Project Titles Extraction
        List<String> projects = parserService.extractProjects(resume);
        assertEquals(3, projects.size(), "Must extract exactly 3 distinct project titles");
        assertEquals("Automated CNC Milling System", projects.get(0));
        assertEquals("Heat Exchanger Thermal Optimization", projects.get(1));
        assertEquals("Solar Tracking Photovoltaic Array", projects.get(2));

        // 3. Certifications Extraction
        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(1, certs.size());
        assertEquals("Autodesk Certified Professional: Revit for Mechanical Design (Autodesk, 2023)", certs.get(0));
        assertTrue(certs.get(0).contains("Autodesk"));

        // 4. Skills Detection (including from project descriptions)
        List<String> skills = skillEngineService.detectResumeSkills(resume);
        assertTrue(skills.contains("Python"), "Python must be detected");
        assertTrue(skills.contains("Embedded C"), "Embedded C must be detected from project description and skills");
        assertTrue(skills.contains("C"), "C must be detected");

        // 5. ATS Sub-scores Alignment
        assertEquals(100, atsScoringService.calculateProjectsScore(projects.size()), "3 extracted projects must yield 100% project score");
        assertEquals(50, atsScoringService.calculateCertificationScore(certs), "1 extracted cert must yield 50% cert score");
    }

    // ==========================================
    // Synthetic Resume 3: Postgraduate with Multiple Qualifications & AWS Certification
    // ==========================================
    @Test
    @DisplayName("Synthetic Resume 3: Multiple degrees (Ph.D. + M.S.), Stanford & NIT Trichy, AWS cert, 2 project titles")
    void testSyntheticResume3Postgraduate() {
        String resume = "Alice Ray | alice@example.com\n"
                + "EDUCATION\n"
                + "Ph.D. in Computer Science, Stanford University (2022 - 2026)\n"
                + "M.S. in Electrical Engineering, NIT Trichy (2020 - 2022)\n\n"
                + "CERTIFICATIONS\n"
                + "AWS Certified Solutions Architect - Associate (Amazon Web Services, 2023)\n\n"
                + "PROJECTS\n"
                + "- Distributed Key-Value Store: Raft consensus in Java and Spring Boot.\n"
                + "- Autonomous Robot Navigation: Real-time SLAM in C++ and ROS.";

        // 1. Education Extraction (Multiple Qualifications)
        List<String> edu = parserService.extractEducation(resume);
        assertEquals(2, edu.size(), "Must detect exactly 2 qualifications");
        assertTrue(edu.get(0).contains("Ph.D."), "Must detect Ph.D.");
        assertTrue(edu.get(0).contains("Computer Science"), "Must detect Computer Science");
        assertTrue(edu.get(0).contains("Stanford University"), "Must detect Stanford University");
        assertTrue(edu.get(0).contains("2022 - 2026"), "Must detect 2022 - 2026");

        assertTrue(edu.get(1).contains("M.S."), "Must detect M.S.");
        assertTrue(edu.get(1).contains("Electrical Engineering"), "Must detect Electrical Engineering");
        assertTrue(edu.get(1).contains("NIT Trichy"), "Must detect NIT Trichy");
        assertTrue(edu.get(1).contains("2020 - 2022"), "Must detect 2020 - 2022");

        assertFalse(edu.contains("2022 - 2026"), "Years must not be separate entries");
        assertFalse(edu.contains("2020 - 2022"), "Years must not be separate entries");

        // 2. Project Titles Extraction
        List<String> projects = parserService.extractProjects(resume);
        assertEquals(2, projects.size(), "Must extract exactly 2 distinct project titles");
        assertEquals("Distributed Key-Value Store", projects.get(0));
        assertEquals("Autonomous Robot Navigation", projects.get(1));

        // 3. Certifications Extraction
        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(1, certs.size());
        assertEquals("AWS Certified Solutions Architect - Associate (Amazon Web Services, 2023)", certs.get(0));
        assertTrue(certs.get(0).contains("Amazon Web Services"));

        // 4. Skills Detection (from project descriptions)
        List<String> skills = skillEngineService.detectResumeSkills(resume);
        assertTrue(skills.contains("Java"));
        assertTrue(skills.contains("Spring Boot"));
        assertTrue(skills.contains("C++"));

        // 5. ATS Sub-scores Alignment
        assertEquals(75, atsScoringService.calculateProjectsScore(projects.size()), "2 extracted projects must yield 75% project score");
        assertEquals(50, atsScoringService.calculateCertificationScore(certs), "1 cert must yield 50% cert score");
    }

    // ==========================================
    // Synthetic Resume 4: Non-Programming C False Positive Prevention
    // ==========================================
    @Test
    @DisplayName("Synthetic Resume 4: Non-programming 'C' false positive prevention (c/o, Grade C, bullet c)")
    void testSyntheticResume4NonProgrammingC() {
        String resume = "Robert Brown\n"
                + "EXPERIENCE\n"
                + "Address: c/o University Housing, Block 4\n"
                + "Candidate achieved Grade: C in General Chemistry\n"
                + "Key Milestones:\n"
                + "a) Completed orientation\n"
                + "b) Passed safety audit\n"
                + "c) Led team briefing\n"
                + "Accessories: USB-C and Type-C cable";

        // 1. Skill Detection
        List<String> detected = skillEngineService.detectResumeSkills(resume);
        assertFalse(detected.contains("C"), "Must NOT detect 'C' programming language from c/o, Grade: C, or list item c)");

        // 2. Parser Sections
        ResumeSummaryDto summary = parserService.parseResumeSections(resume);
        assertNotNull(summary);
        assertTrue(summary.getEducation().isEmpty(), "No education section in resume");
        assertTrue(summary.getProjects().isEmpty(), "No projects section in resume");
        assertTrue(summary.getCertifications().isEmpty(), "No certifications section in resume");
    }

    // ==========================================
    // Synthetic Resume 5: Full Multi-Section Candidate (Reference Test Case)
    // ==========================================
    @Test
    @DisplayName("Synthetic Resume 5: Reference candidate with 3-tier education, 1 project, 2 certs, and compound achievements section")
    void testSyntheticResume5RealisticCandidate() {
        String resume = "Alex Kumar | alex.kumar@example.com | (555) 123-4567\n"
                + "SUMMARY\n"
                + "Software Engineer with background in full-stack Java development, Spring Boot, and React.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science Engineering, Indian Institute of Technology (2020 - 2024) | CGPA: 8.7\n"
                + "Intermediate (Class XII), Delhi Public School (2018 - 2020) | 92.4%\n"
                + "Matriculation (Class X), St. Xavier's High School (2018) | 94.6%\n\n"
                + "PROJECTS\n"
                + "Resume Fit Analyzer\n"
                + "• Built an automated ATS resume analysis platform using React, Spring Boot, and SQLite.\n"
                + "• Developed REST APIs for job-matching and gap analysis.\n"
                + "• Integrated Apache PDFBox for multi-page resume text parsing.\n\n"
                + "CERTIFICATIONS\n"
                + "• Java Programming for Beginner (Simplilearn)\n"
                + "  - Demonstrated core OOP concepts, exception handling, and data structures.\n"
                + "  - Credential ID: SMP-JAVA-102938\n"
                + "• Introduction to Generative AI Studio (Simplilearn), covering prompt design and foundation models\n\n"
                + "ACHIEVEMENTS & EXTRACURRICULAR\n"
                + "• 1st prize in State Level Science Fair for automated robotics project (2022)\n"
                + "• National Finalist in Hackathon with over 500 competing teams\n"
                + "• Organized campus coding symposium\n\n"
                + "SKILLS\n"
                + "Java, Spring Boot, React, JavaScript, HTML, CSS, SQL, Git, Docker, Problem Solving";

        // 1. Section Segmentation
        Map<String, String> sections = parserService.segmentSections(resume);
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_OTHER));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_SKILLS));

        // 2. Education Extraction (Coherent 3-Tier Education)
        List<String> edu = parserService.extractEducation(resume);
        assertEquals(3, edu.size(), "Must extract exactly 3 coherent qualifications");

        // Degree 1: B.Tech
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Computer Science Engineering"));
        assertTrue(edu.get(0).contains("Indian Institute of Technology"));
        assertTrue(edu.get(0).contains("2020 - 2024"));
        assertTrue(edu.get(0).contains("CGPA: 8.7"));

        // Degree 2: Intermediate
        assertTrue(edu.get(1).contains("Intermediate"));
        assertTrue(edu.get(1).contains("Delhi Public School"));
        assertTrue(edu.get(1).contains("2018 - 2020"));
        assertTrue(edu.get(1).contains("92.4%"));

        // Degree 3: Matriculation
        assertTrue(edu.get(2).contains("Matriculation"));
        assertTrue(edu.get(2).contains("St. Xavier's High School"));
        assertTrue(edu.get(2).contains("2018"));
        assertTrue(edu.get(2).contains("94.6%"));

        // No independent year entries
        assertFalse(edu.contains("2020 - 2024"));
        assertFalse(edu.contains("2018 - 2020"));
        assertFalse(edu.contains("2018"));

        // 3. Project Extraction
        List<String> projects = parserService.extractProjects(resume);
        assertEquals(1, projects.size(), "Must extract only the 1 real project title");
        assertEquals("Resume Fit Analyzer", projects.get(0));

        // 4. Certifications Extraction
        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(2, certs.size(), "Must extract only the 2 valid certifications");
        assertTrue(certs.contains("Java Programming for Beginner (Simplilearn)"));
        assertTrue(certs.contains("Introduction to Generative AI Studio (Simplilearn)"));

        // Achievements, credential ID, and comma clauses MUST NOT be certs
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("science fair")), "Science fair must NOT be a cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("hackathon")), "Hackathon must NOT be a cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("credential id")), "Credential ID must NOT be a cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("covering")), "Comma description must NOT be a cert");

        // 5. Skills Detection
        List<String> skills = skillEngineService.detectResumeSkills(resume);
        assertTrue(skills.contains("Java"));
        assertTrue(skills.contains("Spring Boot"));
        assertTrue(skills.contains("React"));
        assertTrue(skills.contains("Git"));

        // 6. ATS Scoring Alignment
        assertEquals(50, atsScoringService.calculateProjectsScore(projects.size()), "1 extracted project yields 50% project score");
        assertEquals(75, atsScoringService.calculateCertificationScore(certs), "2 extracted certs yield 75% cert score");
        assertEquals(100, atsScoringService.calculateEducationScore(edu), "Education yields 100%");
    }

    @Test
    @DisplayName("Synthetic Resume 4: Real-world patterns (Training & Projects, wrapped certs with dates, Bachelors with 's', High School in institution)")
    void testRealWorldPatternsSynthetic() {
        String resume = "Candidate Name | candidate@example.com\n"
                + "TECHNICAL COMPETENCIES\n"
                + "Programming Language: Java, C, HTML, CSS, JavaScript\n"
                + "Databases: MySQL\n\n"
                + "EDUCATION\n"
                + "Bachelors of Technology in Computer Science Engineering | Sample Institute of Technology & Science\n"
                + "Session: 2024-2028 | Score: 8.6 CGPA\n"
                + "Intermediate | Narayana Jr College\n"
                + "Session: 2022-2024 | Percentage: 91.2%\n"
                + "Matriculation (SSC) | Saraswathi EM High School\n"
                + "Session: 2021-2022 | Percentage: 86.66%\n\n"
                + "TRAINING & PROJECTS\n"
                + "RESUME FIT ANALYZER \u2013 RESUME ANALYSIS & ATS SCORING WEB APPLICATION\n"
                + "Duration: Personal Project (Ongoing)\n"
                + "Environment: VS Code\n"
                + "Languages/Database: Java, JavaScript, React, Spring Boot, SQLite\n"
                + "A web application is being developed to analyze resumes and calculate ATS compatibility scores.\n"
                + "Resume text extraction, skill detection, and job role recommendations are yet to be developed.\n\n"
                + "ACADEMIC ACHIEVEMENTS\n"
                + "Cleared the department-level hackathon and advanced to the institute-level round of SIH 2026.\n\n"
                + "CERTIFICATIONS\n"
                + "Certification on \u201CJava Programming for\n"
                + "Beginners\u201D \u2013 Simplilearn SkillUp, August 2025\n"
                + "Certification on \u201CIntroduction to Generative AI\n"
                + "Studio\u201D \u2013 Simplilearn SkillUp, August 2025\n\n"
                + "EXTRA CURRICULAR & CO-CURRICULAR ACHIEVEMENTS\n"
                + "Trained in piano and achieved 2nd place in a team performance.\n"
                + "Participated in the hackathon at the university.";

        // 1. Section Segmentation
        Map<String, String> sections = parserService.segmentSections(resume);
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION), "Must detect Education");
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS), "Must detect Training & Projects as PROJECTS");
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS), "Must detect Certifications");
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_OTHER), "Must detect Academic Achievements / Extra Curricular as OTHER");

        // 2. Education Extraction
        List<String> edu = parserService.extractEducation(resume);
        assertEquals(3, edu.size(), "Must extract exactly 3 qualifications");
        assertTrue(edu.get(0).contains("B.Tech"), "First degree must be B.Tech");
        assertTrue(edu.get(0).contains("Computer Science Engineering"), "Branch must be Computer Science Engineering");
        assertTrue(edu.get(0).contains("Sample Institute of Technology & Science"), "Institution must be captured");
        assertTrue(edu.get(0).contains("CGPA: 8.6"), "Score must be CGPA: 8.6");

        assertTrue(edu.get(1).contains("Intermediate"), "Second degree must be Intermediate");
        assertTrue(edu.get(1).contains("91.2%"), "Percentage must be 91.2%");

        assertTrue(edu.get(2).contains("Matriculation"), "Third degree must be Matriculation");
        assertTrue(edu.get(2).contains("Saraswathi EM High School"), "School name must be captured");
        assertTrue(edu.get(2).contains("86.66%"), "Percentage must be 86.66%");

        // Verify no false B.E. generated by 'yet to be developed' or 'advanced to the institute'
        assertFalse(edu.stream().anyMatch(e -> e.startsWith("B.E.")), "Must not falsely match 'be' as B.E.");
        assertFalse(edu.stream().anyMatch(e -> e.contains("institute-level")), "Must not treat sentence as institution");

        // 3. Projects Extraction
        List<String> projects = parserService.extractProjects(resume);
        assertEquals(1, projects.size(), "Must extract only the 1 real project");
        assertEquals("Resume Fit Analyzer", projects.get(0), "Title must be properly formatted");

        // 4. Certifications Extraction
        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(2, certs.size(), "Must extract exactly 2 certifications");
        assertTrue(certs.get(0).contains("Java Programming for Beginners"), "Cert 1 must be Java Programming");
        assertTrue(certs.get(1).contains("Introduction to Generative AI Studio"), "Cert 2 must be Generative AI");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("august 2025")), "Dates must not be certs");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("extra curricular")), "Headings must not be certs");

        // 5. Skills Detection
        List<String> skills = skillEngineService.detectResumeSkills(resume);
        assertTrue(skills.contains("Java"));
        assertTrue(skills.contains("JavaScript"));
        assertTrue(skills.contains("React"));
        assertTrue(skills.contains("Spring Boot"));
        assertTrue(skills.contains("MySQL"));

        // 6. ATS Scoring Alignment
        assertEquals(50, atsScoringService.calculateProjectsScore(projects.size()));
        assertEquals(75, atsScoringService.calculateCertificationScore(certs));
        assertEquals(100, atsScoringService.calculateEducationScore(edu));
    }

    @Test
    @DisplayName("Verify Real Resume PDF Extraction Accuracy (if local file present)")
    void testRealPdfExtractionAccuracyIfPresent() throws Exception {
        java.io.File file = new java.io.File("C:/Users/DELL/Downloads/Resume S5 SST 3 1.pdf");
        assumeTrue(file.exists(), "Local PDF test skipped because file is not present on this machine: " + file.getAbsolutePath());

        byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
        PdfExtractorService pdfExtractor = new PdfExtractorService();
        String text = pdfExtractor.extractText("Resume S5 SST 3 1.pdf", bytes);

        Map<String, String> sections = parserService.segmentSections(text);
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_OTHER));

        List<String> edu = parserService.extractEducation(text);
        assertEquals(3, edu.size());
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Madanapalle Institute of Technology & Science"));
        assertTrue(edu.get(0).contains("CGPA: 8.6"));
        assertTrue(edu.get(1).contains("Intermediate"));
        assertTrue(edu.get(1).contains("Narayana Jr College"));
        assertTrue(edu.get(2).contains("Matriculation"));
        assertTrue(edu.get(2).contains("Sri Saraswathi Vidyanikethan EM High School"), "Expected Sri Saraswathi Vidyanikethan EM High School but got: " + edu.get(2));
        assertFalse(edu.stream().anyMatch(e -> e.startsWith("B.E.")));

        List<String> proj = parserService.extractProjects(text);
        assertEquals(1, proj.size());
        assertEquals("Resume Fit Analyzer", proj.get(0));

        List<String> certs = parserService.extractCertifications(text);
        assertEquals(2, certs.size());
        assertTrue(certs.get(0).contains("Java Programming for Beginners"));
        assertTrue(certs.get(1).contains("Introduction to Generative AI Studio"));
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("august 2025")));
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("extra curricular")));

        List<String> skills = skillEngineService.detectResumeSkills(text);
        assertTrue(skills.contains("Java"));
        assertTrue(skills.contains("React"));
        assertTrue(skills.contains("Spring Boot"));
        assertTrue(skills.contains("JavaScript"));
        assertTrue(skills.contains("MySQL"));
        assertTrue(skills.contains("C"));
        assertTrue(skills.contains("Communication"));
        assertFalse(skills.contains("Machine Learning"), "Machine Learning in 'Other Interests' must NOT be detected as a skill");
    }

    @Test
    @DisplayName("Verify Optional Local Mansoor PDF Education Extraction (skipped if file absent)")
    void testOptionalMansoorPdfEducationExtractionIfPresent() throws Exception {
        java.io.File file = new java.io.File("C:/Users/DELL/Downloads/Mansoor_Resume_2K26-2.pdf");
        assumeTrue(file.exists(), "Local PDF test skipped because file is not present on this machine: " + file.getAbsolutePath());

        byte[] bytes = java.nio.file.Files.readAllBytes(file.toPath());
        PdfExtractorService pdfExtractor = new PdfExtractorService();
        String text = pdfExtractor.extractText("Mansoor_Resume_2K26-2.pdf", bytes);

        List<String> edu = parserService.extractEducation(text);
        assertEquals(3, edu.size());
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Madanapalle Institute of Technology & Science"));
        assertTrue(edu.get(0).contains("2024-2028"));
        assertTrue(edu.get(0).contains("CGPA: 8.9"));
        assertTrue(edu.get(1).contains("Intermediate"));
        assertTrue(edu.get(1).contains("Sri Chaithanya Jr College"));
        assertTrue(edu.get(1).contains("2021-2023"));
        assertTrue(edu.get(1).contains("96.6%"));
        assertTrue(edu.get(2).contains("Matriculation"));
        assertTrue(edu.get(2).contains("ZPHS(Boys) High School"), "Expected ZPHS(Boys) High School but got: " + edu.get(2));
        assertTrue(edu.get(2).contains("2020-2021"));
        assertTrue(edu.get(2).contains("98.2%"));
    }

    @Test
    @DisplayName("Verify Portable Real-World Resume Fixture from classpath")
    void testPortableFixtureResource() throws Exception {
        try (java.io.InputStream is = getClass().getResourceAsStream("/portable-real-world-resume.txt")) {
            assertNotNull(is, "Fixture /portable-real-world-resume.txt must exist under src/test/resources");
            String text = new String(is.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);

            Map<String, String> sections = parserService.segmentSections(text);
            assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
            assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
            assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));
            assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_OTHER));

            List<String> edu = parserService.extractEducation(text);
            assertEquals(3, edu.size());
            assertTrue(edu.get(0).contains("B.Tech"));
            assertTrue(edu.get(0).contains("Madanapalle Institute of Technology & Science"));
            assertTrue(edu.get(0).contains("CGPA: 8.6"));
            assertTrue(edu.get(1).contains("Intermediate"));
            assertTrue(edu.get(1).contains("Narayana Jr College"));
            assertTrue(edu.get(2).contains("Matriculation"));
            assertTrue(edu.get(2).contains("Sri Saraswathi Vidyanikethan EM High School"));
            assertFalse(edu.stream().anyMatch(e -> e.startsWith("B.E.")));

            List<String> proj = parserService.extractProjects(text);
            assertEquals(1, proj.size());
            assertEquals("Resume Fit Analyzer", proj.get(0));

            List<String> certs = parserService.extractCertifications(text);
            assertEquals(2, certs.size());
            assertTrue(certs.get(0).contains("Java Programming for Beginners"));
            assertTrue(certs.get(1).contains("Introduction to Generative AI Studio"));
            assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("august 2025")));
            assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("extra curricular")));

            List<String> skills = skillEngineService.detectResumeSkills(text);
            assertTrue(skills.contains("Java"));
            assertTrue(skills.contains("React"));
            assertTrue(skills.contains("Spring Boot"));
            assertTrue(skills.contains("JavaScript"));
            assertTrue(skills.contains("MySQL"));
            assertTrue(skills.contains("C"));
            assertTrue(skills.contains("Communication"));
            assertFalse(skills.contains("Machine Learning"), "Machine Learning in 'Other Interests' must NOT be detected as a skill");
        }
    }
}
