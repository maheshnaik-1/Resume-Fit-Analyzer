package com.resumeanalyzer.benchmark;

import com.resumeanalyzer.benchmark.Phase315CompatBenchmarkRunner.CompatCase;
import com.resumeanalyzer.benchmark.Phase315CompatBenchmarkRunner.CompatDataset;
import com.resumeanalyzer.benchmark.Phase315CompatBenchmarkRunner.CompatReport;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase315CompatBenchmarkTest {

    @Test
    @DisplayName("1. All 12 Phase 3.15 PDF fixtures exist and ground-truth skills match SkillCatalog v1.1.0")
    void testFixturesAndAnnotationsValid() throws Exception {
        Phase315CompatBenchmarkRunner runner = new Phase315CompatBenchmarkRunner();
        CompatDataset dataset = runner.loadDataset();

        assertEquals("1.0.0", dataset.datasetVersion());
        assertEquals(12, dataset.cases().size());

        Set<String> canonical = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        Set<String> ids = new HashSet<>();
        for (CompatCase tc : dataset.cases()) {
            assertTrue(ids.add(tc.id()), "Duplicate id: " + tc.id());
            assertNotNull(Phase315CompatBenchmarkTest.class.getResourceAsStream(
                    Phase315CompatBenchmarkRunner.PDF_RESOURCE_DIR + tc.file()
            ), "Missing fixture PDF: " + tc.file());
            for (String s : tc.expectedResumeSkills()) {
                assertTrue(canonical.contains(s), tc.id() + " unknown resume skill: " + s);
            }
            for (String s : tc.expectedRequiredSkills()) {
                assertTrue(canonical.contains(s), tc.id() + " unknown required skill: " + s);
            }
        }
    }

    @Test
    @DisplayName("2. All 12 Phase 3.15 PDFs extract cleanly, run deterministically, preserve invariants, and write JSON report")
    void testExtractionDeterminismAndInvariants() throws Exception {
        Phase315CompatBenchmarkRunner runner = new Phase315CompatBenchmarkRunner();
        CompatDataset dataset = runner.loadDataset();

        CompatReport first = runner.run(dataset);
        CompatReport second = runner.run(dataset);

        assertEquals(12, first.totalPdfs());
        assertEquals(12, first.extractionSucceededCount());
        assertEquals(0, first.extractionFailedCount());

        assertEquals(first.resumeSkillMetrics(), second.resumeSkillMetrics());
        assertEquals(first.jdRequiredSkillMetrics(), second.jdRequiredSkillMetrics());
        assertEquals(first.requirementExtractionMetrics(), second.requirementExtractionMetrics());
        assertEquals(first.statusConfusionMatrix(), second.statusConfusionMatrix());
        assertEquals(first.findings(), second.findings());

        assertEquals("1.1.0", first.catalogVersion());
        assertEquals(76, first.canonicalSkillCount());
        assertEquals(72, first.aliasMappingCount());
        assertEquals(18, first.roleCount());
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        assertEquals(12, first.atsFormulaConsistentCases());
        assertEquals(12, first.atsDeterministicCases());
        assertEquals(12, first.atsInBoundsCases());

        Path out = Path.of("target", "phase315_compat_benchmark_results.json");
        runner.writeJsonReport(first, out);
        assertTrue(Files.exists(out));
    }
}
