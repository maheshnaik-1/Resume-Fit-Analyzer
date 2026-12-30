package com.resumeanalyzer.benchmark;

import com.resumeanalyzer.benchmark.Phase312BenchmarkRunner.BenchmarkCase;
import com.resumeanalyzer.benchmark.Phase312BenchmarkRunner.BenchmarkDataset;
import com.resumeanalyzer.benchmark.Phase312BenchmarkRunner.BenchmarkReport;
import com.resumeanalyzer.benchmark.Phase312BenchmarkRunner.ExpectedRequirement;
import com.resumeanalyzer.benchmark.Phase312BenchmarkRunner.PrecisionRecallF1;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase312BenchmarkTest {

    private static final Set<String> VALID_CATEGORIES = Set.of("EXPERIENCE", "EDUCATION", "CERTIFICATION");
    private static final Set<String> VALID_LEVELS = Set.of("MANDATORY", "PREFERRED", "UNSPECIFIED", "NEGATED");
    private static final Set<String> VALID_STATUSES = Set.of("SATISFIED", "MISSING", "INSUFFICIENT_EVIDENCE");

    @Test
    @DisplayName("1. Dataset integrity and annotation validity")
    void testDatasetIntegrityAndAnnotations() throws Exception {
        Phase312BenchmarkRunner runner = new Phase312BenchmarkRunner();
        BenchmarkDataset dataset = runner.loadDataset();

        assertEquals("1.0.0", dataset.datasetVersion());
        assertEquals("1.0.0", dataset.annotationVersion());
        assertEquals(20, dataset.cases().size());

        Set<String> canonicalSkills = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        Set<String> seenIds = new HashSet<>();

        for (BenchmarkCase tc : dataset.cases()) {
            assertTrue(seenIds.add(tc.id()), "Duplicate case id: " + tc.id());
            assertFalse(tc.title().isBlank());
            assertTrue(tc.expectedAtsScore() >= 0.0 && tc.expectedAtsScore() <= 100.0);

            for (String s : tc.expectedResumeSkills()) {
                assertTrue(canonicalSkills.contains(s), tc.id() + " unknown resume skill: " + s);
            }
            for (String s : tc.expectedRequiredSkills()) {
                assertTrue(canonicalSkills.contains(s), tc.id() + " unknown required skill: " + s);
            }
            for (String s : tc.expectedPreferredSkills()) {
                assertTrue(canonicalSkills.contains(s), tc.id() + " unknown preferred skill: " + s);
            }
            for (ExpectedRequirement er : tc.expectedRequirements()) {
                assertTrue(VALID_CATEGORIES.contains(er.category()), tc.id() + " bad category: " + er.category());
                assertTrue(VALID_LEVELS.contains(er.level()), tc.id() + " bad level: " + er.level());
                assertTrue(VALID_STATUSES.contains(er.status()), tc.id() + " bad status: " + er.status());
            }
        }
    }

    @Test
    @DisplayName("2. Metric computation formula accuracy")
    void testPrecisionRecallF1Calculation() {
        PrecisionRecallF1 prf = Phase312BenchmarkRunner.computePrf(8, 2, 2);
        assertEquals(0.8, prf.precision(), 0.0001);
        assertEquals(0.8, prf.recall(), 0.0001);
        assertEquals(0.8, prf.f1(), 0.0001);

        PrecisionRecallF1 zero = Phase312BenchmarkRunner.computePrf(0, 0, 0);
        assertEquals(1.0, zero.precision(), 0.0001);
        assertEquals(1.0, zero.recall(), 0.0001);
        assertEquals(1.0, zero.f1(), 0.0001);
    }

    @Test
    @DisplayName("3. Benchmark runs deterministically, preserves ATS Option B & catalogs, and writes JSON report")
    void testDeterministicExecutionAndInvariants() throws Exception {
        Phase312BenchmarkRunner runner = new Phase312BenchmarkRunner();
        BenchmarkDataset dataset = runner.loadDataset();

        BenchmarkReport report1 = runner.run(dataset);
        BenchmarkReport report2 = runner.run(dataset);
        assertEquals(report1, report2, "Benchmark results must be strictly deterministic");

        // Protected invariants
        assertEquals("1.1.0", report1.catalogVersion());
        assertEquals(76, report1.canonicalSkillCount());
        assertEquals(72, report1.aliasMappingCount());
        assertEquals(18, report1.roleCount());
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        // ATS Option B consistency on every single benchmark case
        assertEquals(dataset.cases().size(), report1.atsFormulaConsistentCases());
        assertEquals(dataset.cases().size(), report1.atsDeterministicCases());
        assertEquals(dataset.cases().size(), report1.atsInBoundsCases());

        Path out = Path.of("target", "phase312_benchmark_results.json");
        runner.writeJsonReport(report1, out);
        assertTrue(Files.exists(out));
    }
}
