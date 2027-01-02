package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;
import com.resumeanalyzer.service.requirements.RequirementMatchStatus;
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

class Phase316AdversarialFixesTest {

    private SkillEngineService skillEngine;
    private JobRequirementIntelligenceService reqService;

    @BeforeEach
    void setUp() {
        ResumeSectionParserService parser = new ResumeSectionParserService();
        skillEngine = new SkillEngineService(parser);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-30T00:00:00Z"), ZoneOffset.UTC);
        reqService = new JobRequirementIntelligenceService(parser, fixedClock);
    }

    private void assertParity(String resume) {
        List<String> legacy = skillEngine.detectResumeSkills(resume);
        SkillEvidenceLedger ledger = skillEngine.extractEvidence(resume);
        assertEquals(legacy, ledger.getQualifyingSkills(), "Parity mismatch for: " + resume);
    }

    @Test
    @DisplayName("D1. Third-party, passive platform-ops, and colleague ownership are suppressed while personal contrast clauses survive")
    void testD1OwnershipGuardsAndContrast() {
        String passive = "PROJECTS\nPortal App\n- Wrote UI pages; deployed application to the existing Kubernetes cluster managed by platform ops.";
        assertTrue(skillEngine.detectResumeSkills(passive).isEmpty());
        assertParity(passive);

        String collabContrast = "EXPERIENCE\nBackend Engineer | Demo Corp | Jan 2023 - Dec 2025\n"
                + "- Collaborated with the data science team who built models in TensorFlow and PyTorch while I built REST APIs in Java.";
        assertEquals(List.of("Java", "REST API"), skillEngine.detectResumeSkills(collabContrast));
        assertParity(collabContrast);

        String observer = "EXPERIENCE\nJunior Engineer | Demo Corp | Jan 2024 - Dec 2025\n"
                + "- Observed while a senior engineer configured AWS infrastructure.\n"
                + "- My colleague handled Azure deployment pipelines.";
        assertTrue(skillEngine.detectResumeSkills(observer).isEmpty());
        assertParity(observer);

        // Positive preservation: genuine personal ownership still detected
        String personal = "EXPERIENCE\nCloud Engineer | Demo Corp | Jan 2023 - Dec 2025\n"
                + "- Managed Kubernetes clusters on AWS and built REST APIs in Java.";
        assertEquals(List.of("AWS", "Java", "Kubernetes", "REST API"), skillEngine.detectResumeSkills(personal));
        assertParity(personal);
    }

    @Test
    @DisplayName("D2. Negative resume statements suppress denied skills without suppressing SKILLS or contrast clauses")
    void testD2NegationStatements() {
        String neg = "SUMMARY\nNo experience with Kubernetes or Azure. Have not worked with MongoDB.\n\nSKILLS\nJava, SQL";
        assertEquals(List.of("Java", "SQL"), skillEngine.detectResumeSkills(neg));
        assertParity(neg);

        String lacks = "SUMMARY\nLacks hands-on experience in Docker; seeking roles to gain exposure to AWS.";
        assertTrue(skillEngine.detectResumeSkills(lacks).isEmpty());
        assertParity(lacks);

        String contrast = "SUMMARY\nNo experience with Kubernetes, but I built REST APIs in Java and Docker.";
        assertEquals(List.of("Docker", "Java", "REST API"), skillEngine.detectResumeSkills(contrast));
        assertParity(contrast);
    }

    @Test
    @DisplayName("D3. Career objective role-seeking with modifiers and 'working with' never leaks skills")
    void testD3ObjectiveRoleSeeking() {
        String obj = "CAREER OBJECTIVE\nSeeking a Senior DevOps role working with Kubernetes, AWS, Docker, and CI/CD.\n\nSKILLS\nLinux, Git";
        assertEquals(List.of("Git", "Linux"), skillEngine.detectResumeSkills(obj));
        assertParity(obj);

        // Legitimate personal statement remains detected
        String genuine = "SUMMARY\nSenior DevOps engineer with hands-on experience working with Kubernetes and Docker.";
        assertEquals(List.of("Docker", "Kubernetes"), skillEngine.detectResumeSkills(genuine));
        assertParity(genuine);
    }

    @Test
    @DisplayName("D4. Tag-only project labels are excluded from demonstrated evidence while Tech Stack stays eligible")
    void testD4TagsLabelExclusion() {
        String tags = "PROJECTS\nTags: Java, Python, Docker, AWS, Kubernetes.";
        assertTrue(skillEngine.detectResumeSkills(tags).isEmpty());
        assertParity(tags);

        String stack = "PROJECTS\nTech Stack: Java, Docker";
        assertEquals(List.of("Docker", "Java"), skillEngine.detectResumeSkills(stack));
        assertParity(stack);
    }

    @Test
    @DisplayName("D5. Standalone REFERENCES, INTERESTS, and HOBBIES sections never leak skills in unstructured fallback")
    void testD5UnrelatedSections() {
        String refs = "REFERENCES\nDr. Alex Example (AWS Solutions Architect, Java Lead at Demo Corp)\n\n"
                + "INTERESTS\nReading about Kubernetes, Machine Learning, and Docker.\n\n"
                + "HOBBIES\nTinkering with Python scripts.";
        assertTrue(skillEngine.detectResumeSkills(refs).isEmpty());
        assertParity(refs);

        // Mixed with legitimate SKILLS section
        String mixed = "SKILLS\nSQL, Git\n\nHOBBIES\nTinkering with Python scripts.";
        assertEquals(List.of("Git", "SQL"), skillEngine.detectResumeSkills(mixed));
        assertParity(mixed);
    }

    @Test
    @DisplayName("D6. 'Familiarizing myself with' is treated as incidental while demonstrated skills survive")
    void testD6FamiliarizingIncidental() {
        String mixed = "PROJECTS\nOrder Service\n- Built REST APIs using Java and PostgreSQL.\n- Familiarizing myself with Kubernetes.";
        assertEquals(List.of("Java", "PostgreSQL", "REST API"), skillEngine.detectResumeSkills(mixed));
        assertFalse(skillEngine.detectResumeSkills(mixed).contains("Kubernetes"));
        assertParity(mixed);
    }

    @Test
    @DisplayName("D7. Certification negation phrases classify as MISSING while obtained certs stay SATISFIED")
    void testD7CertificationNegationAndInvariants() {
        String jd = "Required: PMP, AZ-104, CKA, CISSP.";
        String resume = "CERTIFICATIONS\n"
                + "- PMP (Issued 2024)\n"
                + "- Currently pursuing AZ-104\n"
                + "- CKA (Expired 2023)\n"
                + "- Do not hold CISSP";
        var profile = reqService.analyzeAndCompare(jd, resume);
        assertEquals(RequirementMatchStatus.SATISFIED, statusFor(profile, "PMP"));
        assertEquals(RequirementMatchStatus.INSUFFICIENT_EVIDENCE, statusFor(profile, "AZ-104"));
        assertEquals(RequirementMatchStatus.MISSING, statusFor(profile, "CKA"));
        assertEquals(RequirementMatchStatus.MISSING, statusFor(profile, "CISSP"));

        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(reqService.analyzeAndCompare("Required: CISSP.", "CERTIFICATIONS\n- Never obtained CISSP"), "CISSP"));
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(reqService.analyzeAndCompare("Required: PMP.", "CERTIFICATIONS\n- Not certified in PMP"), "PMP"));
        assertEquals(RequirementMatchStatus.MISSING,
                statusFor(reqService.analyzeAndCompare("Required: CKA.", "CERTIFICATIONS\n- Don't hold CKA"), "CKA"));

        // Protected invariants
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());
        assertEquals("1.1.0", SkillCatalog.CATALOG_VERSION);
        assertEquals(76, SkillCatalog.CANONICAL_SKILLS.size());
        assertEquals(72, SkillCatalog.SKILL_ALIASES.size());
    }

    private RequirementMatchStatus statusFor(com.resumeanalyzer.service.requirements.JobRequirementProfile profile, String label) {
        return profile.comparisonResults().stream()
                .filter(c -> label.equals(c.requirementLabel()))
                .findFirst()
                .orElseThrow()
                .status();
    }
}
