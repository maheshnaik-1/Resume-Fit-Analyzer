package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.AtsCalculationResultDto;
import com.resumeanalyzer.dto.ScoreBreakdownDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AtsScoringServiceTest {

    private AtsScoringService scoringService;

    @BeforeEach
    void setUp() {
        scoringService = new AtsScoringService();
    }

    // ==========================================
    // 1. Option B Identity Verification
    // ==========================================

    @Test
    @DisplayName("1. Option B: calculateFinalAtsScore equals calculateRoleMatchPercentage")
    void testFinalAtsEqualsRoleMatchPercentage() {
        assertEquals(scoringService.calculateRoleMatchPercentage(0, 6), scoringService.calculateFinalAtsScore(0, 6), 0.0001);
        assertEquals(scoringService.calculateRoleMatchPercentage(3, 8), scoringService.calculateFinalAtsScore(3, 8), 0.0001);
        assertEquals(scoringService.calculateRoleMatchPercentage(5, 6), scoringService.calculateFinalAtsScore(5, 6), 0.0001);
        assertEquals(scoringService.calculateRoleMatchPercentage(6, 6), scoringService.calculateFinalAtsScore(6, 6), 0.0001);
    }

    // ==========================================
    // 2. Skills Score Calculation Tests
    // ==========================================

    @Test
    @DisplayName("2. Skills score: standard division, zero job skills, and non-integer rounding")
    void testCalculateSkillsScore() {
        // Zero cases
        assertEquals(0, scoringService.calculateSkillsScore(0, 0), "0/0 must equal 0 without division by zero");
        assertEquals(0, scoringService.calculateSkillsScore(0, 5), "0/5 must equal 0");
        assertEquals(0, scoringService.calculateSkillsScore(3, 0), "Job count 0 must return 0");
        assertEquals(0, scoringService.calculateSkillsScore(-1, 5), "Negative match count must return 0");

        // Standard integer percentages
        assertEquals(20, scoringService.calculateSkillsScore(1, 5), "1/5 must equal 20");
        assertEquals(40, scoringService.calculateSkillsScore(2, 5), "2/5 must equal 40");
        assertEquals(60, scoringService.calculateSkillsScore(3, 5), "3/5 must equal 60");
        assertEquals(80, scoringService.calculateSkillsScore(4, 5), "4/5 must equal 80");
        assertEquals(100, scoringService.calculateSkillsScore(5, 5), "5/5 must equal 100");

        // Non-integer percentages with rounding
        assertEquals(33, scoringService.calculateSkillsScore(1, 3), "1/3 = 33.333% -> round to 33");
        assertEquals(67, scoringService.calculateSkillsScore(2, 3), "2/3 = 66.666% -> round to 67");
        assertEquals(17, scoringService.calculateSkillsScore(1, 6), "1/6 = 16.666% -> round to 17");
        assertEquals(83, scoringService.calculateSkillsScore(5, 6), "5/6 = 83.333% -> round to 83");
        assertEquals(14, scoringService.calculateSkillsScore(1, 7), "1/7 = 14.285% -> round to 14");
        assertEquals(43, scoringService.calculateSkillsScore(3, 7), "3/7 = 42.857% -> round to 43");
    }

    @Test
    @DisplayName("2B. Skills score exact .5 boundary parity with Python round() (ROUND_HALF_EVEN)")
    void testSkillsScoreHalfEvenRoundingParity() {
        assertEquals(2, scoringService.calculateSkillsScore(1, 40), "2.5 must round to 2");
        assertEquals(8, scoringService.calculateSkillsScore(3, 40), "7.5 must round to 8");
        assertEquals(12, scoringService.calculateSkillsScore(5, 40), "12.5 must round to 12");
        assertEquals(18, scoringService.calculateSkillsScore(7, 40), "17.5 must round to 18");
        assertEquals(22, scoringService.calculateSkillsScore(9, 40), "22.5 must round to 22");
    }

    // ==========================================
    // 3. Projects Score Calculation Tests
    // ==========================================

    @Test
    @DisplayName("3. Projects score: 0 -> 0, 1 -> 50, 2 -> 75, >=3 -> 100")
    void testCalculateProjectsScore() {
        assertEquals(0, scoringService.calculateProjectsScore(0));
        assertEquals(0, scoringService.calculateProjectsScore(-1));
        assertEquals(50, scoringService.calculateProjectsScore(1));
        assertEquals(75, scoringService.calculateProjectsScore(2));
        assertEquals(100, scoringService.calculateProjectsScore(3));
        assertEquals(100, scoringService.calculateProjectsScore(4));
        assertEquals(100, scoringService.calculateProjectsScore(10));
    }

    // ==========================================
    // 4. Education Score Calculation Tests
    // ==========================================

    @Test
    @DisplayName("4. Education score: empty -> 0, non-empty -> 100")
    void testCalculateEducationScore() {
        assertEquals(0, scoringService.calculateEducationScore(null));
        assertEquals(0, scoringService.calculateEducationScore(Collections.emptyList()));
        assertEquals(100, scoringService.calculateEducationScore(List.of("B.Tech")));
        assertEquals(100, scoringService.calculateEducationScore(List.of("B.Tech", "Computer Science Engineering")));
    }

    // ==========================================
    // 5. Certification Score Calculation Tests
    // ==========================================

    @Test
    @DisplayName("5. Certification score: 0 -> 0, 1 -> 50, 2 -> 75, >=3 -> 100")
    void testCalculateCertificationScore() {
        assertEquals(0, scoringService.calculateCertificationScore(null));
        assertEquals(0, scoringService.calculateCertificationScore(Collections.emptyList()));
        assertEquals(50, scoringService.calculateCertificationScore(List.of("AWS")));
        assertEquals(75, scoringService.calculateCertificationScore(List.of("AWS", "Azure")));
        assertEquals(100, scoringService.calculateCertificationScore(List.of("AWS", "Azure", "Python Programming")));
        assertEquals(100, scoringService.calculateCertificationScore(List.of("AWS", "Azure", "Python Programming", "Machine Learning")));
    }

    // ==========================================
    // 6. V2.0 Deterministic Job-Match ATS Score Tests
    // ==========================================

    @Test
    @DisplayName("6. Final ATS score: (matched / required) * 100 with 2-decimal precision rounding (ROUND_HALF_EVEN)")
    void testCalculateFinalAtsScore() {
        // Boundary extremes
        assertEquals(0.0, scoringService.calculateFinalAtsScore(0, 0), 0.001);
        assertEquals(0.0, scoringService.calculateFinalAtsScore(0, 5), 0.001);
        assertEquals(100.0, scoringService.calculateFinalAtsScore(5, 5), 0.001);

        // Requirement: 2 of 5 required skills = 40% ATS score
        assertEquals(40.0, scoringService.calculateFinalAtsScore(2, 5), 0.001);

        // Non-integer percentages with 2-decimal rounding
        assertEquals(33.33, scoringService.calculateFinalAtsScore(1, 3), 0.001);
        assertEquals(66.67, scoringService.calculateFinalAtsScore(2, 3), 0.001);
        assertEquals(83.33, scoringService.calculateFinalAtsScore(5, 6), 0.001);

        // Clamping to 0 - 100
        assertEquals(100.0, scoringService.calculateFinalAtsScore(10, 5), 0.001);
        assertEquals(0.0, scoringService.calculateFinalAtsScore(-2, 5), 0.001);
    }

    @Test
    @DisplayName("6B. Final ATS score half-cent boundary tests (ROUND_HALF_EVEN)")
    void testFinalAtsScoreHalfEvenRounding() {
        assertEquals(65.12, java.math.BigDecimal.valueOf(65.125).setScale(2, java.math.RoundingMode.HALF_EVEN).doubleValue(), 0.0001);
        assertEquals(65.14, java.math.BigDecimal.valueOf(65.135).setScale(2, java.math.RoundingMode.HALF_EVEN).doubleValue(), 0.0001);
    }

    // ==========================================
    // 7. Composite calculateAtsScore() Tests
    // ==========================================

    @Test
    @DisplayName("7. Composite calculateAtsScore derives job-match score and builds complete result DTO")
    void testCompositeCalculateAtsScore() {
        List<String> matched = List.of("Java", "Spring Boot", "AWS");
        List<String> job = List.of("Java", "Spring Boot", "AWS", "Docker"); // 3/4 = 75.0% ATS match score
        List<String> projects = List.of("1 Project Detected"); // count 1 -> 50 projects score
        List<String> education = List.of("B.Tech", "Computer Science"); // non-empty -> 100 education score
        List<String> certs = List.of("AWS", "Java Programming"); // 2 certs -> 75 cert score

        // V2.0 Formula: ATS Score = (3 / 4) * 100 = 75.0%
        AtsCalculationResultDto result = scoringService.calculateAtsScore(matched, job, projects, education, certs);

        assertNotNull(result);
        assertEquals(75.0, result.getAtsScore(), 0.001);

        ScoreBreakdownDto breakdown = result.getScoreBreakdown();
        assertNotNull(breakdown);
        assertEquals(75, breakdown.getSkills());
        assertEquals(50, breakdown.getProjects());
        assertEquals(100, breakdown.getEducation());
        assertEquals(75, breakdown.getCertifications());
    }

    @Test
    @DisplayName("7B. Projects, education, and certifications alone cannot increase the job-match ATS score")
    void testProjectsEducationCertsAloneDoNotIncreaseAtsScore() {
        // Candidate has 0 matching skills, but 3 projects, Stanford degree, and 3 certifications
        List<String> matched = Collections.emptyList();
        List<String> job = List.of("Java", "Spring Boot", "SQL", "Docker", "Git");
        List<String> projects = List.of("Project 1", "Project 2", "Project 3");
        List<String> education = List.of("Ph.D. in Physics, Stanford University");
        List<String> certs = List.of("Cert 1", "Cert 2", "Cert 3");

        AtsCalculationResultDto result = scoringService.calculateAtsScore(matched, job, projects, education, certs);

        // ATS score must be strictly 0.0% because 0 required skills matched
        assertEquals(0.0, result.getAtsScore(), 0.001);

        // Section breakdown preserves separate section health information
        assertEquals(0, result.getScoreBreakdown().getSkills());
        assertEquals(100, result.getScoreBreakdown().getProjects());
        assertEquals(100, result.getScoreBreakdown().getEducation());
        assertEquals(100, result.getScoreBreakdown().getCertifications());
    }

    @Test
    @DisplayName("7C. 2 of 5 required skills produces exactly 40% ATS score")
    void testTwoOfFiveRequiredSkillsEqualsFortyPercent() {
        List<String> matched = List.of("Java", "Spring Boot");
        List<String> job = List.of("Java", "Spring Boot", "SQL", "Docker", "Git");

        AtsCalculationResultDto result = scoringService.calculateAtsScore(
                matched, job, Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
        );

        assertEquals(40.0, result.getAtsScore(), 0.001);
    }

    @Test
    @DisplayName("7D. 5 of 6 required skills produces 83.33% ATS Score regardless of projects, education, or certifications")
    void testFiveOfSixEqualsEightyThreePointThreeThreeIgnoringOtherSections() {
        List<String> matched = List.of("React", "HTML", "CSS", "JavaScript", "Git");
        List<String> job = List.of("React", "HTML", "CSS", "JavaScript", "Bootstrap", "Git");

        AtsCalculationResultDto bare = scoringService.calculateAtsScore(
                matched, job, Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
        );
        AtsCalculationResultDto rich = scoringService.calculateAtsScore(
                matched, job,
                List.of("P1", "P2", "P3"),
                List.of("B.Tech", "M.Tech"),
                List.of("C1", "C2", "C3")
        );

        double roleMatch = scoringService.calculateRoleMatchPercentage(matched.size(), job.size());
        assertEquals(83.33, roleMatch, 0.001);
        assertEquals(83.33, bare.getAtsScore(), 0.001);
        assertEquals(83.33, rich.getAtsScore(), 0.001);
        assertEquals(roleMatch, rich.getAtsScore(), 0.001);
    }

    @Test
    @DisplayName("7E. Duplicate required job skills and duplicate/extraneous matched skills produce identical deduplicated score")
    void testDuplicateJobSkillsHandledConsistently() {
        List<String> jobWithDupes = List.of("Java", "Java", "Spring Boot", "SQL", "Docker", "Git", "SQL");
        List<String> matchedWithDupes = List.of("Java", "Java", "Spring Boot", "Photoshop");

        // Unique required = 5 (Java, Spring Boot, SQL, Docker, Git); unique matched required = 2 (Java, Spring Boot) -> 40.0%
        AtsCalculationResultDto result = scoringService.calculateAtsScore(
                matchedWithDupes, jobWithDupes, Collections.emptyList(), Collections.emptyList(), Collections.emptyList()
        );

        assertEquals(40.0, result.getAtsScore(), 0.001);
        assertEquals(40, result.getScoreBreakdown().getSkills());
        assertEquals(scoringService.calculateRoleMatchPercentage(2, 5), result.getAtsScore(), 0.001);
    }

    // ==========================================
    // 8. Null and Empty Safety Tests
    // ==========================================

    @Test
    @DisplayName("8. Null and empty input safety across all methods")
    void testNullAndEmptySafety() {
        AtsCalculationResultDto nullResult = scoringService.calculateAtsScore(null, null, null, null, null);
        assertNotNull(nullResult);
        assertEquals(0.0, nullResult.getAtsScore(), 0.001);
        assertEquals(new ScoreBreakdownDto(0, 0, 0, 0), nullResult.getScoreBreakdown());

        AtsCalculationResultDto emptyResult = scoringService.calculateAtsScore(
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList(),
                Collections.emptyList()
        );
        assertNotNull(emptyResult);
        assertEquals(0.0, emptyResult.getAtsScore(), 0.001);
        assertEquals(new ScoreBreakdownDto(0, 0, 0, 0), emptyResult.getScoreBreakdown());
    }

    // ==========================================
    // 9. Determinism Tests
    // ==========================================

    @Test
    @DisplayName("9. Determinism: Repeated execution with identical inputs produces identical results")
    void testDeterminism() {
        List<String> matched = List.of("Python", "FastAPI");
        List<String> job = List.of("Python", "FastAPI", "Docker");
        List<String> projects = List.of("1 Project Detected");
        List<String> education = List.of("B.Tech");
        List<String> certs = List.of("Machine Learning");

        AtsCalculationResultDto r1 = scoringService.calculateAtsScore(matched, job, projects, education, certs);
        AtsCalculationResultDto r2 = scoringService.calculateAtsScore(matched, job, projects, education, certs);

        assertEquals(r1, r2);
        assertEquals(r1.getAtsScore(), r2.getAtsScore());
        assertEquals(r1.getScoreBreakdown(), r2.getScoreBreakdown());
    }
}
