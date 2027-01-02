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
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase311AdvancedRequirementMatchingTest {

    private JobRequirementIntelligenceService service;
    private AtsScoringService atsScoringService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
        service = new JobRequirementIntelligenceService(new ResumeSectionParserService(), fixedClock);
        atsScoringService = new AtsScoringService();
    }

    @Test
    @DisplayName("1. Technology-specific experience avoids inflating passing bullet mentions with full role duration")
    void testTechnologySpecificExperienceNoInflation() {
        String jd = "Required: 3+ years of Java experience and 3+ years of AWS experience.";
        String resume = "EXPERIENCE\n"
                + "Java Backend Engineer | Acme Corp | Jan 2022 - Dec 2025\n"
                + "- Built REST services and occasionally deployed on AWS.";

        JobRequirementProfile result = service.analyzeAndCompare(jd, resume);
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(result, "3+ years (Java)"));
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(result, "3+ years (AWS)"));

        // Explicit tech duration counts accurately even when shorter than total career duration
        String explicitShort = "SUMMARY\n"
                + "5 years of Python experience and 1 year of Java experience.\n\n"
                + "EXPERIENCE\n"
                + "Python Engineer | Beta Corp | Jan 2021 - Dec 2025";
        JobRequirementProfile shortResult = service.analyzeAndCompare("Required: 3+ years of Java experience.", explicitShort);
        assertEquals(RequirementMatchStatus.MISSING, statusFor(shortResult, "3+ years (Java)"));

        // Unmapped specific technologies (e.g., Rust, Kafka) must NEVER fall back to overall career duration
        String javaOnly5Yrs = "EXPERIENCE\nJava Engineer | Acme | Jan 2021 - Dec 2025";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare("Required: 3+ years of Rust experience.", javaOnly5Yrs), "3+ years (Rust)"));
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare("Required: 3+ years of Kafka experience.", javaOnly5Yrs), "3+ years (Kafka)"));

        // General domain (e.g., "backend") may validly compare against overall full-time experience
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare("Required: 3+ years of backend experience.", javaOnly5Yrs), "3+ years (backend)"));

        // JavaScript role must never satisfy Java experience
        String jsOnly = "EXPERIENCE\nJavaScript Engineer | Acme | Jan 2021 - Dec 2025";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare("Required: 3+ years of Java experience.", jsOnly), "3+ years (Java)"));
    }

    @Test
    @DisplayName("2. Overlapping and consecutive technology roles merge cleanly; internships stay excluded")
    void testOverlappingConsecutiveAndInternshipExperience() {
        String jd = "Required: 4+ years of Java experience.";

        // Overlapping Java roles: Jan 2022-Dec 2024 + Jan 2023-Dec 2025 = 4.0 years (NOT 6.0 years)
        String overlappingJava = "EXPERIENCE\n"
                + "Java Developer | Acme | Jan 2022 - Dec 2024\n"
                + "Java Engineer | Beta | Jan 2023 - Dec 2025";
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare(jd, overlappingJava), "4+ years (Java)"));

        // Overlapping only 3.0 years total against 4+ required -> MISSING
        String overlapping3 = "EXPERIENCE\n"
                + "Java Developer | Acme | Jan 2023 - Dec 2024\n"
                + "Java Engineer | Beta | Jan 2024 - Dec 2025";
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(service.analyzeAndCompare(jd, overlapping3), "4+ years (Java)"));

        // Consecutive roles with Tech Stack line: 2 yrs + 2 yrs = 4.0 yrs
        String consecutive = "EXPERIENCE\n"
                + "Backend Engineer | Acme | Jan 2021 - Dec 2022\n"
                + "Tech Stack: Java, PostgreSQL\n\n"
                + "Software Engineer | Beta | Jan 2023 - Dec 2024\n"
                + "Tech Stack: Java, Docker";
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare(jd, consecutive), "4+ years (Java)"));

        // Java internship + 1 year full-time Java must NOT satisfy 4+ years
        String internPlusJunior = "EXPERIENCE\n"
                + "Java Software Intern | Acme | Jan 2020 - Dec 2023\n"
                + "Java Developer | Beta | Jan 2025 - Dec 2025";
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(service.analyzeAndCompare(jd, internPlusJunior), "4+ years (Java)"));
    }

    @Test
    @DisplayName("3. Education equivalence distinguishes equivalent (B.E./B.Tech), related (B.Sc/BCA), and unrelated (B.Com) degrees")
    void testEducationEquivalenceAndNonEquivalence() {
        String jdBtech = "Required: B.Tech in Computer Science.";

        // Equivalent B.E. -> SATISFIED preserving original B.E. evidence
        JobRequirementProfile beResp = service.analyzeAndCompare(jdBtech, "EDUCATION\nB.E. in Computer Science (2019 - 2023)");
        RequirementComparisonItem beItem = beResp.comparisonResults().get(0);
        assertEquals(RequirementMatchStatus.SATISFIED, beItem.status());
        assertEquals(List.of("B.E."), beItem.evidenceReferences());
        assertTrue(beItem.explanation().contains("Equivalent qualification"));

        // Related technical degree B.Sc -> INSUFFICIENT_EVIDENCE (NOT SATISFIED, NOT MISSING)
        JobRequirementProfile bscResp = service.analyzeAndCompare(jdBtech, "EDUCATION\nB.Sc in Computer Science (2019 - 2022)");
        RequirementComparisonItem bscItem = bscResp.comparisonResults().get(0);
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, bscItem.status());
        assertEquals(List.of("B.Sc"), bscItem.evidenceReferences());

        // M.E. equivalent to M.Tech
        JobRequirementProfile meResp = service.analyzeAndCompare("Required: M.Tech.", "EDUCATION\nM.E. in Software Engineering");
        assertEquals(RequirementMatchStatus.SATISFIED, meResp.comparisonResults().get(0).status());
        assertEquals(List.of("M.E."), meResp.comparisonResults().get(0).evidenceReferences());

        // MCA is related, NOT equivalent to M.Tech
        JobRequirementProfile mcaResp = service.analyzeAndCompare("Required: M.Tech.", "EDUCATION\nMCA (2020 - 2023)");
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, mcaResp.comparisonResults().get(0).status());

        // Unrelated B.Com and non-STEM B.Sc/B.S./Ph.D. -> MISSING (not falsely labeled related)
        JobRequirementProfile bcomResp = service.analyzeAndCompare(jdBtech, "EDUCATION\nB.Com (2019 - 2022)");
        assertEquals(RequirementMatchStatus.MISSING, bcomResp.comparisonResults().get(0).status());
        assertEquals(RequirementMatchStatus.MISSING,
                service.analyzeAndCompare(jdBtech, "EDUCATION\nB.Sc in History (2019 - 2022)").comparisonResults().get(0).status());
        assertEquals(RequirementMatchStatus.MISSING,
                service.analyzeAndCompare(jdBtech, "EDUCATION\nB.S. in Biology (2019 - 2022)").comparisonResults().get(0).status());
        assertEquals(RequirementMatchStatus.MISSING,
                service.analyzeAndCompare(jdBtech, "EDUCATION\nPh.D. in Physics (2018 - 2022)").comparisonResults().get(0).status());

        // Missing education section -> INSUFFICIENT_EVIDENCE
        JobRequirementProfile noEduResp = service.analyzeAndCompare(jdBtech, "SKILLS\nJava, SQL");
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, noEduResp.comparisonResults().get(0).status());
    }

    @Test
    @DisplayName("4. Certification alias normalization matches SAA-C03 / CKA / AZ-104 while enforcing obtained/planned/expired/negated states")
    void testCertificationAliasesAndStates() {
        String awsJd = "Required: AWS Certified Solutions Architect.";

        // Alias SAA-C03 obtained -> SATISFIED
        assertEquals(RequirementMatchStatus.SATISFIED,
                service.analyzeAndCompare(awsJd, "CERTIFICATIONS\n- SAA-C03 (Issued 2025)").comparisonResults().get(0).status());

        // Alias SAA-C03 planned -> INSUFFICIENT_EVIDENCE
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                service.analyzeAndCompare(awsJd, "CERTIFICATIONS\n- Planning to pursue SAA-C03").comparisonResults().get(0).status());

        // Alias Certified Kubernetes Administrator expired -> MISSING
        assertEquals(RequirementMatchStatus.MISSING,
                service.analyzeAndCompare("Required: CKA.", "CERTIFICATIONS\n- Certified Kubernetes Administrator (Expired 2023)")
                        .comparisonResults().get(0).status());

        // Alias Certified Kubernetes Administrator obtained -> SATISFIED
        assertEquals(RequirementMatchStatus.SATISFIED,
                service.analyzeAndCompare("Required: CKA.", "CERTIFICATIONS\n- Certified Kubernetes Administrator (2025)")
                        .comparisonResults().get(0).status());

        // Job titles & bare skills are never treated as certifications
        JobRequirementProfile noise = service.extractRequirements(
                "Seeking an AWS Developer, Azure Engineer, and Kubernetes Administrator with AWS skills."
        );
        assertTrue(noise.certificationRequirements().isEmpty(),
                "Job titles and skills must not become certifications: " + noise.certificationRequirements());
    }

    @Test
    @DisplayName("5. Requirement classification preserves UNSPECIFIED, handles contrast clauses, and protects mandatory from unrelated words")
    void testRequirementClassificationEdgeCases() {
        // No heading -> UNSPECIFIED
        JobRequirementProfile unspec = service.extractRequirements("B.Tech in Computer Science.");
        assertEquals(RequirementLevel.UNSPECIFIED, unspec.educationRequirements().get(0).level());

        // Contrast clause: B.Tech mandatory, M.Tech preferred
        JobRequirementProfile contrast = service.extractRequirements("B.Tech is required, but M.Tech is preferred.");
        assertEquals(RequirementLevel.MANDATORY, contrast.educationRequirements().stream()
                .filter(e -> e.acceptedDegrees().contains("B.Tech")).findFirst().orElseThrow().level());
        assertEquals(RequirementLevel.PREFERRED, contrast.educationRequirements().stream()
                .filter(e -> e.acceptedDegrees().contains("M.Tech")).findFirst().orElseThrow().level());

        // Domain word "bonus" does not demote mandatory experience
        JobRequirementProfile bonusWord = service.extractRequirements(
                "Required: 3+ years of experience building bonus payroll systems."
        );
        assertEquals(RequirementLevel.MANDATORY, bonusWord.experienceRequirements().get(0).level());

        // Parenthetical skill preference does not demote mandatory duration
        JobRequirementProfile parenPref = service.extractRequirements(
                "Required: 3+ years of experience (Java preferred)."
        );
        assertEquals(RequirementLevel.MANDATORY, parenPref.experienceRequirements().get(0).level());

        // Protected invariants
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
        assertEquals(66.67, atsScoringService.calculateFinalAtsScore(2, 3), 0.0001);
    }

    @Test
    @DisplayName("6. Numeric MM/YYYY employment date ranges merge accurately, exclude internships, and ignore invalid numeric dates")
    void testNumericMmYyyyDateRanges() {
        String java4YrJd = "Required: 4+ years of Java experience.";

        // Overlapping 01/2022 - 12/2024 + Jan 2023 - Dec 2025 merges to 4.0 years (48 months) -> SATISFIED
        String overlappingResume = "SKILLS\nJava\n\nEXPERIENCE\n"
                + "Java Software Intern | Demo Corp | 01/2020 - 12/2021\n"
                + "Java Developer | Example A | 01/2022 - 12/2024\n"
                + "Java Engineer | Example B | Jan 2023 - Dec 2025";
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare(java4YrJd, overlappingResume), "4+ years (Java)"));

        // Internship-only MM/YYYY range does not satisfy full-time requirement
        String internOnly = "SKILLS\nJava\n\nEXPERIENCE\nJava Intern | Demo Corp | 01/2020 - 12/2024";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare(java4YrJd, internOnly), "4+ years (Java)"));

        // Single-digit month + en-dash + Present must not inflate via "2022 - Present" suffix
        // Fixed clock is 2026-12-30: 06/2022 - 12/2026 = 55 months (4 yrs 7 mos); 5+ years (60 mos) must stay MISSING
        String midYearPresent = "SKILLS\nJava\n\nEXPERIENCE\nJava Developer | Demo Corp | 6/2022 \u2013 Present";
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(service.analyzeAndCompare("Required: 5+ years of Java experience.", midYearPresent), "5+ years (Java)"));
        assertEquals(RequirementMatchStatus.SATISFIED,
                statusFor(service.analyzeAndCompare("Required: 4+ years of Java experience.", midYearPresent), "4+ years (Java)"));

        // Invalid months, DD/MM/YYYY, MM/YYYY/DD, YYYY/MM, and reversed ranges are ignored safely
        String invalidDates = "SKILLS\nJava\n\nEXPERIENCE\n"
                + "Java Developer | A | 13/2020 - 12/2024\n"
                + "Java Developer | B | 00/2020 - 12/2024\n"
                + "Java Developer | C | 12/01/2020 - 12/12/2024\n"
                + "Java Developer | D | 01/2020/15 - 12/2024/30\n"
                + "Java Developer | E | 2020/01 - 2024/12\n"
                + "Java Developer | F | 05/2025 - 01/2024";
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                statusFor(service.analyzeAndCompare(java4YrJd, invalidDates), "4+ years (Java)"));
    }

    private RequirementMatchStatus statusFor(JobRequirementProfile profile, String label) {
        return profile.comparisonResults().stream()
                .filter(item -> label.equals(item.requirementLabel()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing comparison item '" + label + "' in " + profile.comparisonResults()))
                .status();
    }
}
