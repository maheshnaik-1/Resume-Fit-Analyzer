package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.ResumeSummaryDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class ResumeSectionParserServiceTest {

    private ResumeSectionParserService parserService;

    @BeforeEach
    void setUp() {
        parserService = new ResumeSectionParserService();
    }

    // ==========================================
    // 1. Education Extraction Tests
    // ==========================================

    @Test
    @DisplayName("Education: B.Tech and Bachelor of Technology matching")
    void testEducationBTech() {
        List<String> r1 = parserService.extractEducation("Education: B.Tech in Computer Science");
        assertTrue(r1.stream().anyMatch(e -> e.contains("B.Tech")));
        assertTrue(r1.stream().anyMatch(e -> e.contains("Computer Science")));

        List<String> r2 = parserService.extractEducation("Degree: Bachelor of Technology from ABC University");
        assertTrue(r2.stream().anyMatch(e -> e.contains("B.Tech")));
        assertTrue(r2.stream().anyMatch(e -> e.contains("ABC University")));

        List<String> r3 = parserService.extractEducation("Completed b.tech in 2024");
        assertTrue(r3.stream().anyMatch(e -> e.contains("B.Tech")));
        assertFalse(r3.contains("2024"), "Year must NOT be a separate entry");
    }

    @Test
    @DisplayName("Education: M.Tech matching")
    void testEducationMTech() {
        List<String> r = parserService.extractEducation("Education: M.Tech in CSE");
        assertTrue(r.stream().anyMatch(e -> e.contains("M.Tech")));
        assertTrue(r.stream().anyMatch(e -> e.contains("Computer Science Engineering")));
    }

    @Test
    @DisplayName("Education: BCA and MCA matching")
    void testEducationBcaMca() {
        List<String> r1 = parserService.extractEducation("Candidate holds a BCA degree.");
        assertTrue(r1.stream().anyMatch(e -> e.contains("BCA")));

        List<String> r2 = parserService.extractEducation("Candidate holds an MCA in Information Technology.");
        assertTrue(r2.stream().anyMatch(e -> e.contains("MCA")));
        assertTrue(r2.stream().anyMatch(e -> e.contains("Information Technology")));
    }

    @Test
    @DisplayName("Education: B.Sc and Diploma matching")
    void testEducationBScDiploma() {
        List<String> r1 = parserService.extractEducation("Degree: B.Sc in Computer Science");
        assertTrue(r1.stream().anyMatch(e -> e.contains("B.Sc")));
        assertTrue(r1.stream().anyMatch(e -> e.contains("Computer Science")));

        List<String> r2 = parserService.extractEducation("Qualifications: Diploma in IT");
        assertTrue(r2.stream().anyMatch(e -> e.contains("Diploma")));
        assertTrue(r2.stream().anyMatch(e -> e.contains("Information Technology")));
    }

    @Test
    @DisplayName("Education: Branch matching (CSE, Computer Science, IT)")
    void testEducationBranches() {
        List<String> r1 = parserService.extractEducation("Specialization in CSE");
        assertTrue(r1.stream().anyMatch(e -> e.contains("Computer Science Engineering")));

        List<String> r2 = parserService.extractEducation("Degree in Computer Science Engineering");
        assertTrue(r2.stream().anyMatch(e -> e.contains("Computer Science Engineering")));

        List<String> r3 = parserService.extractEducation("Major: Computer Science");
        assertTrue(r3.stream().anyMatch(e -> e.contains("Computer Science")));

        List<String> r4 = parserService.extractEducation("Stream: IT");
        assertTrue(r4.stream().anyMatch(e -> e.contains("Information Technology")));

        List<String> r5 = parserService.extractEducation("Department of Information Technology");
        assertTrue(r5.stream().anyMatch(e -> e.contains("Information Technology")));
    }

    @Test
    @DisplayName("Education: Empty or null text returns empty list")
    void testEducationEmptyText() {
        assertTrue(parserService.extractEducation(null).isEmpty());
        assertTrue(parserService.extractEducation("").isEmpty());
        assertTrue(parserService.extractEducation("   ").isEmpty());
    }

    // ==========================================
    // 2. Certification Extraction Tests
    // ==========================================

    @Test
    @DisplayName("Certifications: Case-insensitive matching and canonical output names")
    void testCertificationsMatching() {
        String text = "Certifications: AWS Certified Developer, proficient in PYTHON PROGRAMMING and Machine Learning.";
        List<String> certs = parserService.extractCertifications(text);

        assertEquals(3, certs.size());
        assertTrue(certs.contains("AWS Certified Developer") || certs.contains("AWS"));
        assertTrue(certs.contains("Python Programming"));
        assertTrue(certs.contains("Machine Learning"));
    }

    @Test
    @DisplayName("Certifications: Generative AI, Azure, Google Cloud, Data Science, Java Programming")
    void testAllCertifications() {
        String text = "Certified in Java Programming, Generative AI, azure, GOOGLE CLOUD, and data science.";
        List<String> certs = parserService.extractCertifications(text);

        assertEquals(5, certs.size());
        assertTrue(certs.contains("Java Programming"));
        assertTrue(certs.contains("Generative AI"));
        assertTrue(certs.contains("Azure"));
        assertTrue(certs.contains("Google Cloud"));
        assertTrue(certs.contains("Data Science"));
    }

    @Test
    @DisplayName("Certifications: Unrelated text produces no false positives")
    void testCertificationsNoFalsePositives() {
        String text = "Experienced software developer with strong problem solving and communication skills.";
        List<String> certs = parserService.extractCertifications(text);
        assertTrue(certs.isEmpty());
    }

    // ==========================================
    // 3. Project Extraction Tests
    // ==========================================

    @Test
    @DisplayName("Projects: Zero projects detected")
    void testProjectsZero() {
        String text = "Experienced developer working on enterprise applications.";
        List<String> projects = parserService.extractProjects(text);
        assertTrue(projects.isEmpty());
    }

    @Test
    @DisplayName("Projects: One project detected")
    void testProjectsOne() {
        String text = "Completed a single project on ecommerce.";
        List<String> projects = parserService.extractProjects(text);

        assertEquals(1, projects.size());
        assertEquals("1 Project Detected", projects.get(0));
    }

    @Test
    @DisplayName("Projects: Two projects detected")
    void testProjectsTwo() {
        // "major project" matches both "project" (1) and "major project" (1) -> count 2
        String text = "Completed a major project on ecommerce.";
        List<String> projects = parserService.extractProjects(text);

        assertEquals(1, projects.size());
        assertEquals("2 Projects Detected", projects.get(0));
    }

    @Test
    @DisplayName("Projects: More than three project keyword matches clamped to 3")
    void testProjectsClampedToThree() {
        String text = "Project 1: mini project. Project 2: major project. Project 3: personal project. Academic project 4.";
        List<String> projects = parserService.extractProjects(text);

        assertEquals(1, projects.size());
        assertEquals("3 Projects Detected", projects.get(0));
    }

    // ==========================================
    // 4. Composite & Determinism Tests
    // ==========================================

    @Test
    @DisplayName("Composite parseResumeSections returns structured ResumeSummaryDto")
    void testCompositeParsing() {
        String text = "B.Tech in Computer Science Engineering. Certified in AWS. Completed a single project.";
        ResumeSummaryDto dto = parserService.parseResumeSections(text);

        assertNotNull(dto);
        assertEquals(List.of("B.Tech in Computer Science Engineering"), dto.getEducation());
        assertEquals(List.of("AWS"), dto.getCertifications());
        assertEquals(List.of("1 Project Detected"), dto.getProjects());
    }

    @Test
    @DisplayName("Determinism: Multiple calls with identical input return identical output")
    void testParsingDeterminism() {
        String text = "MCA graduate in Information Technology with Python Programming certification and personal project experience.";

        ResumeSummaryDto dto1 = parserService.parseResumeSections(text);
        ResumeSummaryDto dto2 = parserService.parseResumeSections(text);

        assertEquals(dto1.getEducation(), dto2.getEducation());
        assertEquals(dto1.getCertifications(), dto2.getCertifications());
        assertEquals(dto1.getProjects(), dto2.getProjects());
    }

    // ==========================================
    // 5. Section Segmentation Tests (Stage 1)
    // ==========================================

    @Test
    @DisplayName("Segmentation: Standard multi-line resume with all core sections")
    void testSegmentSectionsStandardResume() {
        String resume = "John Doe\njohn@example.com\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science Engineering, IIT Delhi (2019 - 2023)\n\n"
                + "PROJECTS\n"
                + "- E-Commerce Platform: Built with Java and Spring Boot\n"
                + "- Task Tracker: Real-time collaborative kanban board\n\n"
                + "CERTIFICATIONS\n"
                + "AWS Certified Solutions Architect\n\n"
                + "SKILLS\n"
                + "Java, Spring Boot, MySQL, Git";

        Map<String, String> sections = parserService.segmentSections(resume);

        assertTrue(parserService.hasRecognizedSections(sections));
        assertEquals("John Doe\njohn@example.com", sections.get(ResumeSectionParserService.SECTION_HEADER));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_EDUCATION).contains("B.Tech in Computer Science Engineering"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_PROJECTS).contains("E-Commerce Platform"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_CERTIFICATIONS).contains("AWS Certified Solutions Architect"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_SKILLS).contains("Java, Spring Boot"));
    }

    @Test
    @DisplayName("Segmentation: Heading variations (Academic Background, Key Projects, Licenses & Certifications, Core Competencies)")
    void testSegmentSectionsHeadingVariations() {
        String resume = "ACADEMIC BACKGROUND\n"
                + "Master of Science in Data Science, Stanford University\n\n"
                + "KEY PROJECTS\n"
                + "1. Neural Network Framework from scratch\n\n"
                + "LICENSES & CERTIFICATIONS\n"
                + "TensorFlow Developer Certificate\n\n"
                + "CORE COMPETENCIES\n"
                + "Python, PyTorch, Deep Learning";

        Map<String, String> sections = parserService.segmentSections(resume);

        assertTrue(parserService.hasRecognizedSections(sections));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_EDUCATION).contains("Master of Science"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_PROJECTS).contains("Neural Network Framework"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_CERTIFICATIONS).contains("TensorFlow Developer Certificate"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_SKILLS).contains("Python, PyTorch"));
    }

    @Test
    @DisplayName("Segmentation: Inline headings with colon delimiter")
    void testSegmentSectionsInlineWithColon() {
        String text = "Profile: Experienced developer. "
                + "Education: B.Tech in CSE. "
                + "Projects: 1. Chat Application. "
                + "Certifications: AWS Developer. "
                + "Skills: Java, React.";

        Map<String, String> sections = parserService.segmentSections(text);

        assertTrue(parserService.hasRecognizedSections(sections));
        assertEquals("Experienced developer.", sections.get(ResumeSectionParserService.SECTION_SUMMARY));
        assertEquals("B.Tech in CSE.", sections.get(ResumeSectionParserService.SECTION_EDUCATION));
        assertEquals("1. Chat Application.", sections.get(ResumeSectionParserService.SECTION_PROJECTS));
        assertEquals("AWS Developer.", sections.get(ResumeSectionParserService.SECTION_CERTIFICATIONS));
        assertEquals("Java, React.", sections.get(ResumeSectionParserService.SECTION_SKILLS));
    }

    @Test
    @DisplayName("Segmentation: Missing sections are gracefully omitted from map")
    void testSegmentSectionsMissingSections() {
        String text = "EDUCATION\n"
                + "B.Com in Accounting, Mumbai University\n\n"
                + "PROJECTS\n"
                + "Financial Audit Automation Tool";

        Map<String, String> sections = parserService.segmentSections(text);

        assertTrue(parserService.hasRecognizedSections(sections));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_PROJECTS));
        assertFalse(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));
        assertFalse(sections.containsKey(ResumeSectionParserService.SECTION_SKILLS));
    }

    @Test
    @DisplayName("Segmentation: Unconventional section ordering (Projects first, Education last)")
    void testSegmentSectionsUnconventionalOrdering() {
        String text = "TECHNICAL SKILLS\n"
                + "Python, Docker\n\n"
                + "PROJECTS\n"
                + "Log Aggregator\n\n"
                + "EDUCATION\n"
                + "B.Sc in Computer Science";

        Map<String, String> sections = parserService.segmentSections(text);

        assertTrue(parserService.hasRecognizedSections(sections));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_SKILLS).contains("Python, Docker"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_PROJECTS).contains("Log Aggregator"));
        assertTrue(sections.get(ResumeSectionParserService.SECTION_EDUCATION).contains("B.Sc in Computer Science"));
    }

    @Test
    @DisplayName("Segmentation: Null, empty, blank, and unstructured text with no headings")
    void testSegmentSectionsEdgeCases() {
        assertTrue(parserService.segmentSections(null).isEmpty());
        assertTrue(parserService.segmentSections("").isEmpty());
        assertTrue(parserService.segmentSections("   ").isEmpty());
        assertFalse(parserService.hasRecognizedSections(null));
        assertFalse(parserService.hasRecognizedSections(Map.of()));

        // Text without recognized headings returns empty map
        String unstructured = "Just a short paragraph about software development and problem solving.";
        Map<String, String> sections = parserService.segmentSections(unstructured);
        assertTrue(sections.isEmpty());
        assertFalse(parserService.hasRecognizedSections(sections));
    }

    // ==========================================
    // 6. Project Title Extraction Tests (Stage 2)
    // ==========================================

    @Test
    @DisplayName("Projects: Numbered project titles extracted cleanly without descriptions")
    void testProjectsExtractionNumberedTitles() {
        String resume = "PROJECTS\n"
                + "1. Portfolio Risk Assessment Tool: Built financial risk analysis using Excel and Python.\n"
                + "2. Corporate Tax Calculator: Automated tax bracket computation for corporate clients.\n\n"
                + "SKILLS\n"
                + "Python, Excel";

        List<String> projects = parserService.extractProjects(resume);

        assertEquals(2, projects.size());
        assertEquals("Portfolio Risk Assessment Tool", projects.get(0));
        assertEquals("Corporate Tax Calculator", projects.get(1));
    }

    @Test
    @DisplayName("Projects: Bulleted project titles extracted cleanly with colons and dashes")
    void testProjectsExtractionBulletedTitles() {
        String resume = "PROJECTS\n"
                + "- Automated CNC Milling System: Optimized toolpath latency using Embedded C.\n"
                + "• Solar Tracking Mechanism - Dual-axis PV tracker controlled by Arduino.\n"
                + "* Drone Aerodynamic Airfoil: CFD analysis with MATLAB and Python.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Mechanical Engineering";

        List<String> projects = parserService.extractProjects(resume);

        assertEquals(3, projects.size());
        assertEquals("Automated CNC Milling System", projects.get(0));
        assertEquals("Solar Tracking Mechanism", projects.get(1));
        assertEquals("Drone Aerodynamic Airfoil", projects.get(2));
    }

    @Test
    @DisplayName("Projects: Missing projects section returns empty list without fabricating entries")
    void testProjectsExtractionMissingProjectsSection() {
        String resume = "EDUCATION\n"
                + "B.Tech in Computer Science Engineering, IIT Delhi (2019 - 2023)\n\n"
                + "SKILLS\n"
                + "Java, Spring Boot, MySQL, Git";

        List<String> projects = parserService.extractProjects(resume);

        assertNotNull(projects);
        assertTrue(projects.isEmpty(), "When Projects section is absent in a structured resume, zero projects must be fabricated");
    }

    @Test
    @DisplayName("Projects: Project labels and parenthesized tech stacks extracted cleanly")
    void testProjectsExtractionLabeledAndParentheses() {
        String resume = "KEY PROJECTS\n"
                + "Project 1: Distributed Key-Value Store (Java, Spring Boot)\n"
                + "Title: Autonomous Robot Navigation | C++, ROS\n\n"
                + "EDUCATION\n"
                + "M.S. in Computer Science";

        List<String> projects = parserService.extractProjects(resume);

        assertEquals(2, projects.size());
        assertEquals("Distributed Key-Value Store", projects.get(0));
        assertEquals("Autonomous Robot Navigation", projects.get(1));
    }

    // ==========================================
    // 7. Expanded Education Extraction Tests (Stage 3)
    // ==========================================

    @Test
    @DisplayName("Education: B.Com in Accounting & Finance with University and Dates (No CS bias)")
    void testEducationCommerceBackground() {
        String resume = "SUMMARY\n"
                + "Accountant with knowledge of IT systems and computer science fundamentals.\n\n"
                + "EDUCATION\n"
                + "Bachelor of Commerce (B.Com) in Accounting & Finance\n"
                + "University of Mumbai (2020 - 2023)\n\n"
                + "SKILLS\n"
                + "Excel, Accounting, Financial Analysis";

        List<String> edu = parserService.extractEducation(resume);

        assertEquals(1, edu.size(), "Should have exactly 1 coherent qualification entry");
        assertTrue(edu.get(0).contains("B.Com"));
        assertTrue(edu.get(0).contains("Accounting & Finance"));
        assertTrue(edu.get(0).contains("University of Mumbai"));
        assertTrue(edu.get(0).contains("2020 - 2023"));
        assertFalse(edu.contains("2020 - 2023"), "Years must not be separate entries");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Computer Science")), "Must NOT infer Computer Science from summary text");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Information Technology")), "Must NOT infer IT from summary text");
    }

    @Test
    @DisplayName("Education: Mechanical Engineering with IIT Delhi and Dates (No CS bias)")
    void testEducationMechanicalBackgroundNoCSBias() {
        String resume = "SUMMARY\n"
                + "Passionate engineer interested in software development and Computer Science.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Mechanical Engineering, IIT Delhi, 2019 - 2023\n\n"
                + "PROJECTS\n"
                + "Automated CNC Milling System\n\n"
                + "SKILLS\n"
                + "Python, Embedded C";

        List<String> edu = parserService.extractEducation(resume);

        assertEquals(1, edu.size(), "Should have exactly 1 coherent qualification entry");
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Mechanical Engineering"));
        assertTrue(edu.get(0).contains("IIT Delhi"));
        assertTrue(edu.get(0).contains("2019 - 2023"));
        assertFalse(edu.contains("2019 - 2023"), "Years must not be separate entries");
        assertFalse(edu.stream().anyMatch(e -> e.contains("Computer Science")), "Must NOT infer Computer Science from summary text");
    }

    @Test
    @DisplayName("Education: Postgraduate and multiple qualifications (Ph.D. and M.S.)")
    void testEducationPostgraduateAndMultipleDegrees() {
        String resume = "EDUCATION\n"
                + "Ph.D. in Computer Science, Stanford University (2022 - 2026)\n"
                + "M.S. in Electrical Engineering, NIT Trichy (2020 - 2022)";

        List<String> edu = parserService.extractEducation(resume);

        assertEquals(2, edu.size(), "Should have exactly 2 coherent qualification entries");
        // Verify PhD entry preserves its own university and year
        assertTrue(edu.get(0).contains("Ph.D."));
        assertTrue(edu.get(0).contains("Computer Science"));
        assertTrue(edu.get(0).contains("Stanford University"));
        assertTrue(edu.get(0).contains("2022 - 2026"));

        // Verify MS entry preserves its own university and year
        assertTrue(edu.get(1).contains("M.S."));
        assertTrue(edu.get(1).contains("Electrical Engineering"));
        assertTrue(edu.get(1).contains("NIT Trichy"));
        assertTrue(edu.get(1).contains("2020 - 2022"));

        assertFalse(edu.contains("2022 - 2026"), "Years must not be separate entries");
        assertFalse(edu.contains("2020 - 2022"), "Years must not be separate entries");
    }

    @Test
    @DisplayName("Education: Varied qualifications (B.E., BBA, MBA, M.Sc, M.Com)")
    void testEducationVariedQualifications() {
        List<String> r1 = parserService.extractEducation("Education: B.E. in Civil Engineering from Anna University");
        assertTrue(r1.stream().anyMatch(e -> e.contains("B.E.") && e.contains("Civil Engineering") && e.contains("Anna University")));

        List<String> r2 = parserService.extractEducation("Education: MBA in Marketing, Harvard University (2021 - 2023)");
        assertTrue(r2.stream().anyMatch(e -> e.contains("MBA") && e.contains("Marketing") && e.contains("Harvard University") && e.contains("2021 - 2023")));

        List<String> r3 = parserService.extractEducation("Education: BBA in Business Administration, 2022");
        assertTrue(r3.stream().anyMatch(e -> e.contains("BBA") && e.contains("Business Administration") && e.contains("2022")));

        List<String> r4 = parserService.extractEducation("Education: M.Com in Finance");
        assertTrue(r4.stream().anyMatch(e -> e.contains("M.Com") && e.contains("Finance")));
    }

    @Test
    @DisplayName("Education: Missing education section in structured resume returns empty list")
    void testEducationMissingSectionReturnsEmpty() {
        String resume = "PROJECTS\n"
                + "1. Real-Time Chat App\n\n"
                + "SKILLS\n"
                + "Java, Spring Boot";

        List<String> edu = parserService.extractEducation(resume);
        assertNotNull(edu);
        assertTrue(edu.isEmpty(), "Zero education must be returned when section is absent");
    }

    // ==========================================
    // Stage 4: Certification Extraction Tests
    // ==========================================

    @Test
    @DisplayName("Certifications: Synthetic Resume 1 has no certifications section -> returns empty list")
    void testCertificationsSyntheticResume1NoSection() {
        String resume = "John Doe | john@example.com\n"
                + "EDUCATION\n"
                + "Bachelor of Commerce (B.Com) in Accounting & Finance\n"
                + "University of Mumbai (2020 - 2023)\n\n"
                + "SKILLS\n"
                + "Financial Analysis, Excel, Accounting\n\n"
                + "SUMMARY\n"
                + "Passionate about auditing, financial reporting, and tax planning.";

        List<String> certs = parserService.extractCertifications(resume);
        assertNotNull(certs);
        assertTrue(certs.isEmpty(), "Must return empty list when Certifications section is absent");
    }

    @Test
    @DisplayName("Certifications: Synthetic Resume 2 extracts Autodesk Certified Professional with issuer")
    void testCertificationsSyntheticResume2Autodesk() {
        String resume = "Jane Smith | jane@example.com\n"
                + "EDUCATION\n"
                + "B.Tech in Mechanical Engineering, IIT Delhi, 2019 - 2023\n\n"
                + "CERTIFICATIONS\n"
                + "Autodesk Certified Professional: Revit for Mechanical Design (Autodesk, 2023)\n\n"
                + "PROJECTS\n"
                + "1. Automated CNC Milling System\n"
                + "Built a dual-axis milling controller using Arduino and Embedded C.\n\n"
                + "SKILLS\n"
                + "Python, Embedded C, CAD, SolidWorks, Thermodynamics";

        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(1, certs.size());
        assertEquals("Autodesk Certified Professional: Revit for Mechanical Design (Autodesk, 2023)", certs.get(0));
        assertTrue(certs.get(0).contains("Autodesk"));
    }

    @Test
    @DisplayName("Certifications: Synthetic Resume 3 extracts AWS Solutions Architect with issuer")
    void testCertificationsSyntheticResume3AwsSolutionsArchitect() {
        String resume = "Alice Ray | alice@example.com\n"
                + "EDUCATION\n"
                + "Ph.D. in Computer Science, Stanford University (2022 - 2026)\n"
                + "M.S. in Electrical Engineering, NIT Trichy (2020 - 2022)\n\n"
                + "CERTIFICATIONS\n"
                + "AWS Certified Solutions Architect - Associate (Amazon Web Services, 2023)\n\n"
                + "PROJECTS\n"
                + "- Distributed Key-Value Store: Raft consensus in Java and Spring Boot.\n"
                + "- Autonomous Robot Navigation: Real-time SLAM in C++ and ROS.";

        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(1, certs.size());
        assertEquals("AWS Certified Solutions Architect - Associate (Amazon Web Services, 2023)", certs.get(0));
        assertTrue(certs.get(0).contains("Amazon Web Services"));
    }

    @Test
    @DisplayName("Certifications: Does NOT infer certifications from generic skills when section is absent")
    void testCertificationsDoesNotInferFromSkills() {
        String resume = "SUMMARY\n"
                + "Cloud Architect with deep experience in AWS and Docker.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Information Technology\n\n"
                + "SKILLS\n"
                + "AWS, Azure, Google Cloud, Docker, Kubernetes, Java, Python";

        List<String> certs = parserService.extractCertifications(resume);
        assertNotNull(certs);
        assertTrue(certs.isEmpty(), "Must NOT fabricate certifications from skill keywords");
    }

    @Test
    @DisplayName("Certifications: Multiple bulleted certifications with names and issuers")
    void testCertificationsMultipleBulleted() {
        String resume = "CERTIFICATIONS\n"
                + "• AWS Certified Solutions Architect - Associate (Amazon Web Services, 2023)\n"
                + "• Certified Kubernetes Administrator (CKA) - Linux Foundation\n"
                + "• Oracle Certified Professional: Java SE 11 Developer (Oracle)";

        List<String> certs = parserService.extractCertifications(resume);
        assertEquals(3, certs.size());
        assertTrue(certs.get(0).contains("AWS Certified Solutions Architect"));
        assertTrue(certs.get(1).contains("Certified Kubernetes Administrator"));
        assertTrue(certs.get(2).contains("Oracle Certified Professional"));
    }

    // ==========================================
    // Stage 5: Hardened Accuracy Tests
    // ==========================================

    @Test
    @DisplayName("Segmentation: Compound headings (Achievements & Extracurricular, Awards & Honors, Co-curricular)")
    void testCompoundHeadingsSegmentation() {
        String resume = "EDUCATION\n"
                + "B.Tech in Computer Science Engineering\n\n"
                + "CERTIFICATIONS\n"
                + "Java Programming for Beginner\n\n"
                + "ACHIEVEMENTS & EXTRACURRICULAR\n"
                + "1st place in State Science Fair (2022)\n"
                + "Finalist in Smart India Hackathon\n\n"
                + "KEY ACHIEVEMENTS\n"
                + "Published paper on NLP in IEEE conference\n\n"
                + "CO-CURRICULAR ACTIVITIES\n"
                + "Secretary of Robotics Club\n\n"
                + "LEADERSHIP & ACTIVITIES\n"
                + "Lead Organizer of Annual Tech Fest";

        Map<String, String> sections = parserService.segmentSections(resume);

        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS));
        assertTrue(sections.containsKey(ResumeSectionParserService.SECTION_OTHER));

        // Ensure achievements did NOT leak into certifications section
        String certContent = sections.get(ResumeSectionParserService.SECTION_CERTIFICATIONS);
        assertFalse(certContent.contains("Science Fair"), "Achievements must not leak into Certifications");
        assertFalse(certContent.contains("Hackathon"), "Hackathons must not leak into Certifications");
        assertFalse(certContent.contains("Robotics Club"), "Co-curricular must not leak into Certifications");
        assertFalse(certContent.contains("Tech Fest"), "Leadership must not leak into Certifications");
    }

    @Test
    @DisplayName("Certifications: Filter descriptive sub-bullets, prose commas, and achievements")
    void testCertificationsHardeningAndAchievementFiltering() {
        String resume = "CERTIFICATIONS\n"
                + "• Java Programming for Beginner (Simplilearn)\n"
                + "  - Learned fundamentals of OOP, exception handling, and collections.\n"
                + "  - Credential ID: 987654321\n"
                + "• Introduction to Generative AI Studio (Simplilearn), covering prompt engineering and foundation models\n"
                + "• 1st prize in State Level Science Fair\n"
                + "• National Hackathon Finalist\n"
                + "• School topper award in 10th grade";

        List<String> certs = parserService.extractCertifications(resume);

        assertEquals(2, certs.size(), "Only genuine certifications should be extracted");
        assertTrue(certs.contains("Java Programming for Beginner (Simplilearn)"));
        assertTrue(certs.contains("Introduction to Generative AI Studio (Simplilearn)"));

        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("learned")), "Description must not be extracted as cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("credential id")), "Credential ID must not be extracted as cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("covering")), "Prose after comma must not be split into cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("science fair")), "Science fair must not be a cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("hackathon")), "Hackathon must not be a cert");
        assertFalse(certs.stream().anyMatch(c -> c.toLowerCase().contains("topper")), "Topper award must not be a cert");
    }

    @Test
    @DisplayName("Education: Multi-tier qualifications (B.Tech, Intermediate, Matriculation) with schools, dates and scores")
    void testMultiTierEducationWithIntermediateAndMatriculation() {
        String resume = "EDUCATION\n"
                + "B.Tech in Computer Science Engineering, ABC Institute of Technology (2020 - 2024) | CGPA: 8.5\n"
                + "Intermediate (Class XII), Delhi Public School (2018 - 2020) | 92%\n"
                + "Matriculation (Class X), St. Paul's High School (2018) | CGPA: 9.6";

        List<String> edu = parserService.extractEducation(resume);

        assertEquals(3, edu.size(), "Must extract all 3 distinct qualifications");

        // Degree 1: B.Tech
        assertTrue(edu.get(0).contains("B.Tech"));
        assertTrue(edu.get(0).contains("Computer Science Engineering"));
        assertTrue(edu.get(0).contains("ABC Institute of Technology"));
        assertTrue(edu.get(0).contains("2020 - 2024"));
        assertTrue(edu.get(0).contains("CGPA: 8.5"));

        // Degree 2: Intermediate
        assertTrue(edu.get(1).contains("Intermediate"));
        assertTrue(edu.get(1).contains("Delhi Public School"));
        assertTrue(edu.get(1).contains("2018 - 2020"));
        assertTrue(edu.get(1).contains("92%"));

        // Degree 3: Matriculation
        assertTrue(edu.get(2).contains("Matriculation"));
        assertTrue(edu.get(2).contains("St. Paul's High School"));
        assertTrue(edu.get(2).contains("2018"));
        assertTrue(edu.get(2).contains("CGPA: 9.6"));

        // Ensure years are not returned as standalone entries
        assertFalse(edu.contains("2020 - 2024"));
        assertFalse(edu.contains("2018 - 2020"));
        assertFalse(edu.contains("2018"));
    }

    @Test
    @DisplayName("Projects: PDFBox bullet glyphs and action verb description filtering")
    void testProjectBulletsAndActionVerbFiltering() {
        String resume = "PROJECTS\n"
                + "Resume Fit Analyzer\n"
                + "• Built an automated ATS resume analyzer using Spring Boot and React.\n"
                + "– Developed RESTful endpoints and optimized database performance.\n"
                + "▶ Integrated PDF extraction with Apache PDFBox.\n"
                + "✓ Simulated user authentication flow with BCrypt.\n"
                + "• Designed responsive UI layout with dark mode.";

        List<String> projects = parserService.extractProjects(resume);

        assertEquals(1, projects.size(), "Should extract only the 1 true project title");
        assertEquals("Resume Fit Analyzer", projects.get(0));

        assertFalse(projects.stream().anyMatch(p -> p.toLowerCase().startsWith("built")), "Built description must NOT be extracted");
        assertFalse(projects.stream().anyMatch(p -> p.toLowerCase().startsWith("developed")), "Developed description must NOT be extracted");
        assertFalse(projects.stream().anyMatch(p -> p.toLowerCase().startsWith("integrated")), "Integrated description must NOT be extracted");
        assertFalse(projects.stream().anyMatch(p -> p.toLowerCase().startsWith("simulated")), "Simulated description must NOT be extracted");
        assertFalse(projects.stream().anyMatch(p -> p.toLowerCase().startsWith("designed")), "Designed description must NOT be extracted");
    }
}
