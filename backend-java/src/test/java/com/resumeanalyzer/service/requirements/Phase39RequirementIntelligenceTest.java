package com.resumeanalyzer.service.requirements;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.service.AtsScoringService;
import com.resumeanalyzer.service.ResumeSectionParserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase39RequirementIntelligenceTest {

    private JobRequirementIntelligenceService service;
    private AtsScoringService atsScoringService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
        service = new JobRequirementIntelligenceService(new ResumeSectionParserService(), fixedClock);
        atsScoringService = new AtsScoringService();
    }

    @Test
    @DisplayName("1. Experience extraction normalizes fresher, ranges, plus, and minimum requirements")
    void testExperienceExtractionAndNormalization() {
        String jd = "Requirements:\n"
                + "- Fresher or entry-level candidates welcome.\n"
                + "- 0–1 years of experience in backend systems.\n"
                + "- 2+ years of Java development experience.\n"
                + "- 3-5 years of cloud engineering experience.\n"
                + "- Minimum 5 years of distributed systems experience.\n";

        JobRequirementProfile profile = service.extractRequirements(jd);
        List<String> labels = profile.experienceRequirements().stream()
                .map(ExperienceRequirement::normalizedLabel)
                .toList();

        assertTrue(labels.contains("Fresher / Entry-level"), "Missing fresher: " + labels);
        assertTrue(labels.contains("0-1 years"), "Missing 0-1 years: " + labels);
        assertTrue(labels.contains("2+ years"), "Missing 2+ years: " + labels);
        assertTrue(labels.contains("3-5 years"), "Missing 3-5 years: " + labels);
        assertTrue(labels.contains("5+ years"), "Missing 5+ years: " + labels);

        ExperienceRequirement zeroToOne = profile.experienceRequirements().stream()
                .filter(e -> "0-1 years".equals(e.normalizedLabel())).findFirst().orElseThrow();
        assertEquals(0, zeroToOne.minYears());
        assertEquals(1, zeroToOne.maxYears());
        assertTrue(zeroToOne.fresher());
        assertEquals(RequirementLevel.MANDATORY, zeroToOne.level());
    }

    @Test
    @DisplayName("2. Unrelated numbers, company history, dates, and project durations are excluded from experience requirements")
    void testExperienceFalsePositivePrevention() {
        String jd = "About us: Founded in 2010, serving customers for 15+ years in business.\n"
                + "Company has 20+ years of history in fintech.\n"
                + "Project duration: 2 years. 5-year warranty included. 2-year bond.\n"
                + "Candidates must hold a 4-year degree in Computer Science.";

        JobRequirementProfile profile = service.extractRequirements(jd);
        assertTrue(profile.experienceRequirements().isEmpty(),
                "Unrelated numbers/durations must NOT become experience requirements: " + profile.experienceRequirements());
    }

    @Test
    @DisplayName("3. Education extraction captures degrees, relevant degrees, and mandatory vs preferred classification")
    void testEducationExtractionAndClassification() {
        String jd = "Required Qualifications:\n"
                + "- B.Tech / B.E. in Computer Science or Information Technology.\n"
                + "Preferred Qualifications:\n"
                + "- MCA / M.Tech or M.Sc in Data Science.\n"
                + "Education: B.Sc in Mathematics or relevant degree.";

        // Note: standalone "Education:" without mandatory keyword leaves level unchanged (wait: here after Preferred it stays PREFERRED unless unspecified)
        JobRequirementProfile profile = service.extractRequirements(jd);
        assertEquals(3, profile.educationRequirements().size());

        EducationRequirement req1 = profile.educationRequirements().get(0);
        assertEquals(List.of("B.Tech", "B.E."), req1.acceptedDegrees());
        assertEquals("B.Tech / B.E.", req1.normalizedLabel());
        assertEquals(RequirementLevel.MANDATORY, req1.level());
        assertTrue(req1.preferredFields().contains("Computer Science"));

        EducationRequirement req2 = profile.educationRequirements().get(1);
        assertEquals(List.of("M.Tech", "M.Sc", "MCA"), req2.acceptedDegrees());
        assertEquals(RequirementLevel.PREFERRED, req2.level());

        EducationRequirement req3 = profile.educationRequirements().get(2);
        assertEquals(List.of("B.Sc"), req3.acceptedDegrees());
        assertEquals(RequirementLevel.UNSPECIFIED, req3.level(),
                "Neutral 'Education:' heading must reset prior PREFERRED section level to UNSPECIFIED");
        JobRequirementProfile unspecified = service.extractRequirements("B.Tech in Computer Science.");
        assertEquals(1, unspecified.educationRequirements().size());
        assertEquals(RequirementLevel.UNSPECIFIED, unspecified.educationRequirements().get(0).level());

        // Avoid MS Office / verb "to be" false positives
        JobRequirementProfile noise = service.extractRequirements("Must be proficient in MS Office and MS Excel.");
        assertTrue(noise.educationRequirements().isEmpty(),
                "MS Office / verb 'be' must NOT become education requirements: " + noise.educationRequirements());
    }

    @Test
    @DisplayName("4. Certification extraction distinguishes mandatory/preferred and ignores training, coursework, and bare skills")
    void testCertificationExtractionAndFiltering() {
        String jd = "Required:\n"
                + "- AWS Certified Solutions Architect.\n"
                + "- CKA certification.\n"
                + "Preferred:\n"
                + "- PMP or CISSP.\n"
                + "Coursework in Data Structures, training in Java, workshop on Docker, and strong AWS skills.";

        JobRequirementProfile profile = service.extractRequirements(jd);
        List<String> keys = profile.certificationRequirements().stream()
                .map(CertificationRequirement::normalizedKey)
                .toList();

        assertTrue(keys.contains("aws certified solutions architect"), "Missing AWS cert: " + keys);
        assertTrue(keys.contains("cka"), "Missing CKA: " + keys);
        assertTrue(keys.contains("pmp"), "Missing PMP: " + keys);
        assertTrue(keys.contains("cissp"), "Missing CISSP: " + keys);

        assertEquals(RequirementLevel.MANDATORY,
                profile.certificationRequirements().stream().filter(c -> "cka".equals(c.normalizedKey())).findFirst().orElseThrow().level());
        assertEquals(RequirementLevel.PREFERRED,
                profile.certificationRequirements().stream().filter(c -> "pmp".equals(c.normalizedKey())).findFirst().orElseThrow().level());

        // Pure training / coursework / skills AND job titles must yield zero certifications
        JobRequirementProfile nonCerts = service.extractRequirements(
                "Completed training in Java. Relevant coursework in AWS. Strong skills in Azure and Docker. "
                        + "Looking for an AWS Developer, Azure Engineer, Kubernetes Engineer, Oracle Developer, or Salesforce Administrator."
        );
        assertTrue(nonCerts.certificationRequirements().isEmpty(),
                "Training/coursework/skills/job titles must NOT become certifications: " + nonCerts.certificationRequirements());

        // Colon-style Microsoft Certified title and Google Cloud Professional
        JobRequirementProfile colonCerts = service.extractRequirements(
                "Required: Microsoft Certified: Azure Administrator Associate. Preferred: Google Cloud Professional Cloud Architect."
        );
        assertEquals(2, colonCerts.certificationRequirements().size(),
                "Expected 2 vendor certifications, got: " + colonCerts.certificationRequirements());
        assertEquals("microsoft certified azure administrator associate", colonCerts.certificationRequirements().get(0).normalizedKey());
        assertEquals(RequirementLevel.MANDATORY, colonCerts.certificationRequirements().get(0).level());
        assertEquals("google cloud professional cloud architect", colonCerts.certificationRequirements().get(1).normalizedKey());
        assertEquals(RequirementLevel.PREFERRED, colonCerts.certificationRequirements().get(1).level());

        // Domain word "bonus" inside a mandatory clause must NOT demote requirement to PREFERRED
        JobRequirementProfile bonusDomain = service.extractRequirements(
                "Required: Bonus calculation engine experience and 3+ years of experience."
        );
        assertEquals(RequirementLevel.MANDATORY, bonusDomain.experienceRequirements().get(0).level());
    }

    @Test
    @DisplayName("5. Negated and contrast clauses classify accurately without suppressing positive requirements")
    void testNegatedAndAmbiguousRequirements() {
        String jd = "No prior experience required, but B.Tech is required. "
                + "Certifications are not required for this role. "
                + "AWS Certified Developer is optional.";

        JobRequirementProfile profile = service.extractRequirements(jd);
        assertEquals(RequirementLevel.MANDATORY,
                profile.educationRequirements().stream()
                        .filter(e -> e.acceptedDegrees().contains("B.Tech")).findFirst().orElseThrow().level());
        assertEquals(RequirementLevel.PREFERRED,
                profile.certificationRequirements().stream()
                        .filter(c -> c.normalizedKey().contains("aws certified developer")).findFirst().orElseThrow().level());
    }

    @Test
    @DisplayName("6. Resume comparison accurately distinguishes SATISFIED, MISSING, and INSUFFICIENT_EVIDENCE without inventing facts")
    void testResumeComparisonEvidenceGrounded() {
        String jd = "Required:\n"
                + "- 3+ years of experience in backend development.\n"
                + "- B.Tech / B.E. in Computer Science.\n"
                + "- AWS Certified Solutions Architect.\n"
                + "Preferred:\n"
                + "- CKA certification.";

        // Satisfied resume (fixed clock = 2026-12-30; Jan 2022 - Dec 2025 = 4.0 years full-time)
        String strongResume = "EXPERIENCE\n"
                + "Software Engineer | Acme Corp | Jan 2022 - Dec 2025\n"
                + "Built Java microservices.\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science, Example University (2017 - 2021)\n\n"
                + "CERTIFICATIONS\n"
                + "- AWS Certified Solutions Architect";

        JobRequirementProfile strongResult = service.analyzeAndCompare(jd, strongResume);
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(strongResult, RequirementCategory.EXPERIENCE));
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(strongResult, RequirementCategory.EDUCATION));
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(strongResult, RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));
        assertEquals(RequirementMatchStatus.MISSING, statusFor(strongResult, RequirementCategory.CERTIFICATION, "CKA"));

        // Sparse resume with internship only + partial AWS cert + wrong degree
        String weakResume = "EXPERIENCE\n"
                + "Software Engineer Intern | Beta Inc | Jun 2025 - Dec 2025\n\n"
                + "EDUCATION\n"
                + "B.Com, Example College (2022 - 2025)\n\n"
                + "CERTIFICATIONS\n"
                + "- AWS";

        JobRequirementProfile weakResult = service.analyzeAndCompare(jd, weakResume);
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(weakResult, RequirementCategory.EXPERIENCE));
        assertEquals(RequirementMatchStatus.MISSING, statusFor(weakResult, RequirementCategory.EDUCATION));
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(weakResult, RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));
        assertEquals(RequirementMatchStatus.MISSING, statusFor(weakResult, RequirementCategory.CERTIFICATION, "CKA"));

        // Blank resume never invents qualifications
        JobRequirementProfile blankResult = service.analyzeAndCompare(jd, "");
        assertTrue(blankResult.comparisonResults().stream()
                .allMatch(item -> item.status() == RequirementMatchStatus.INSUFFICIENT_EVIDENCE));

        // Short experience (1 year) vs required 3+ years -> MISSING
        String juniorResume = "EXPERIENCE\n"
                + "Developer | Gamma Corp | Jan 2025 - Dec 2025\n\n"
                + "EDUCATION\n"
                + "B.Tech in Computer Science (2020 - 2024)";
        JobRequirementProfile juniorResult = service.analyzeAndCompare(jd, juniorResume);
        assertEquals(RequirementMatchStatus.MISSING, statusFor(juniorResult, RequirementCategory.EXPERIENCE));
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(juniorResult, RequirementCategory.EDUCATION));
    }

    @Test
    @DisplayName("7. Education dates and project durations never inflate professional experience years")
    void testEducationAndProjectDurationsDoNotCountAsExperience() {
        String jd = "Required: 3+ years of experience.";
        String resume = "EDUCATION\n"
                + "B.Tech in Computer Science (2019 - 2023)\n\n"
                + "PROJECTS\n"
                + "Cloud Platform (2020 - 2024)\n"
                + "Built over 4 years as academic coursework.";

        JobRequirementProfile result = service.analyzeAndCompare(jd, resume);
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(result, RequirementCategory.EXPERIENCE));

        // Back-to-back internship followed by full-time role (no blank line) must still count full-time years
        String backToBack = "EXPERIENCE\n"
                + "Software Intern | Acme | Jan 2022 - Jun 2022\n"
                + "Software Engineer | Beta | Jul 2022 - Dec 2025\n";
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare(jd, backToBack), RequirementCategory.EXPERIENCE));

        // Malformed date separator "2020ooo2025" must NOT be parsed as a valid date range
        String malformedDates = "EXPERIENCE\nSoftware Engineer | Acme | 2020ooo2025\n";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare(jd, malformedDates), RequirementCategory.EXPERIENCE));

        // Overlapping roles (Jan 2023 - Dec 2024 + Jan 2024 - Dec 2025 = 3.0 years, NOT 4.0 years)
        String overlapping = "EXPERIENCE\n"
                + "Software Engineer | Acme | Jan 2023 - Dec 2024\n"
                + "Team Lead | Beta | Jan 2024 - Dec 2025\n";
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(service.analyzeAndCompare("Required: 4+ years of experience.", overlapping), RequirementCategory.EXPERIENCE));
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare("Required: 3+ years of experience.", overlapping), RequirementCategory.EXPERIENCE));

        // Multi-line internship entry without blank line before its date range stays excluded
        String multiLineIntern = "EXPERIENCE\nSoftware Intern | Acme\nJan 2020 - Dec 2024\n";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare(jd, multiLineIntern), RequirementCategory.EXPERIENCE));
    }

    @Test
    @DisplayName("8. ATS Option B, 18-role catalog, and 76-skill / 72-alias catalog remain completely unchanged")
    void testProjectInvariantsUnchanged() {
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());

        // ATS Option B depends strictly on matched required skills / total required skills
        assertEquals(50.0, atsScoringService.calculateFinalAtsScore(3, 6), 0.0001);
        assertEquals(66.67, atsScoringService.calculateFinalAtsScore(2, 3), 0.0001);
        assertEquals(0.0, atsScoringService.calculateFinalAtsScore(0, 5), 0.0001);
        assertEquals(100.0, atsScoringService.calculateFinalAtsScore(5, 5), 0.0001);
    }

    @Test
    @DisplayName("9. Multiple distinct experience requirements in one clause preserve domains, deduplicate, and reject unrelated numbers")
    void testMultipleExperienceRequirementsInSingleClause() {
        String jd = "Required: Minimum 5 years of Java experience and 2+ years of AWS experience.";
        JobRequirementProfile profile = service.extractRequirements(jd);
        assertEquals(2, profile.experienceRequirements().size(),
                "Expected both experience requirements, got: " + profile.experienceRequirements());

        ExperienceRequirement first = profile.experienceRequirements().get(0);
        assertEquals("5+ years", first.normalizedLabel());
        assertEquals(5, first.minYears());
        assertEquals("Java", first.domain());
        assertEquals(RequirementLevel.MANDATORY, first.level());

        ExperienceRequirement second = profile.experienceRequirements().get(1);
        assertEquals("2+ years", second.normalizedLabel());
        assertEquals(2, second.minYears());
        assertEquals("AWS", second.domain());
        assertEquals(RequirementLevel.MANDATORY, second.level());

        // Mixed range + plus + exact durations with distinct domains
        String mixed = "Required: 3-5 years of Python experience, 2+ years of Docker experience, and 1 year of SQL experience.";
        JobRequirementProfile mixedProfile = service.extractRequirements(mixed);
        assertEquals(3, mixedProfile.experienceRequirements().size(),
                "Expected 3 distinct requirements, got: " + mixedProfile.experienceRequirements());
        assertEquals(List.of("3-5 years", "2+ years", "1 year"),
                mixedProfile.experienceRequirements().stream().map(ExperienceRequirement::normalizedLabel).toList());
        assertEquals(List.of("Python", "Docker", "SQL"),
                mixedProfile.experienceRequirements().stream().map(ExperienceRequirement::domain).toList());

        // Duplicates are deduplicated cleanly
        String dup = "Required: Minimum 5 years of Java experience. 5+ years of Java experience.";
        JobRequirementProfile dupProfile = service.extractRequirements(dup);
        assertEquals(1, dupProfile.experienceRequirements().size(),
                "Duplicate requirement should be deduplicated: " + dupProfile.experienceRequirements());

        // Unrelated numbers in the same clause must NOT become experience requirements
        String unrelated = "Required: 5+ years of Java experience supporting 1000 users with 2-year warranty and 99% uptime.";
        JobRequirementProfile unrelatedProfile = service.extractRequirements(unrelated);
        assertEquals(1, unrelatedProfile.experienceRequirements().size(),
                "Only Java experience should be extracted: " + unrelatedProfile.experienceRequirements());
        assertEquals("5+ years", unrelatedProfile.experienceRequirements().get(0).normalizedLabel());
        assertEquals("Java", unrelatedProfile.experienceRequirements().get(0).domain());
    }

    @Test
    @DisplayName("10. Certification comparison distinguishes obtained vs pursuing, planned, negated, and expired credentials")
    void testCertificationEvidenceStatusAndNegation() {
        String jd = "Required: AWS Certified Solutions Architect.";

        // Planned / intended -> INSUFFICIENT_EVIDENCE (never SATISFIED)
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(
                service.analyzeAndCompare(jd, "CERTIFICATIONS\n- Planning to pursue AWS Certified Solutions Architect"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));

        // Currently pursuing / in progress -> INSUFFICIENT_EVIDENCE
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(
                service.analyzeAndCompare(jd, "CERTIFICATIONS\n- Currently pursuing AWS Certified Solutions Architect (Expected 2027)"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));

        // Expired / inactive -> MISSING
        assertEquals(RequirementMatchStatus.MISSING, statusFor(
                service.analyzeAndCompare(jd, "CERTIFICATIONS\n- AWS Certified Solutions Architect (Expired 2024)"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));

        // Explicitly negated / not obtained -> MISSING
        assertEquals(RequirementMatchStatus.MISSING, statusFor(
                service.analyzeAndCompare(jd, "CERTIFICATIONS\n- AWS Certified Solutions Architect (not yet completed)"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));

        // Actually obtained -> SATISFIED
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(
                service.analyzeAndCompare(jd, "CERTIFICATIONS\n- AWS Certified Solutions Architect (Issued 2024)"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));

        // Planned mention alongside an actually obtained line -> SATISFIED (obtained wins)
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(
                service.analyzeAndCompare(jd,
                        "CERTIFICATIONS\n- AWS Certified Solutions Architect (Issued 2024)\n- Planning to pursue AWS Certified Solutions Architect - Professional"),
                RequirementCategory.CERTIFICATION, "AWS Certified Solutions Architect"));
    }

    private RequirementMatchStatus statusFor(JobRequirementProfile profile, RequirementCategory category) {
        return profile.comparisonResults().stream()
                .filter(item -> item.category() == category)
                .findFirst()
                .orElseThrow()
                .status();
    }

    private RequirementMatchStatus statusFor(JobRequirementProfile profile, RequirementCategory category, String labelContains) {
        return profile.comparisonResults().stream()
                .filter(item -> item.category() == category && item.requirementLabel().contains(labelContains))
                .findFirst()
                .orElseThrow()
                .status();
    }
}
