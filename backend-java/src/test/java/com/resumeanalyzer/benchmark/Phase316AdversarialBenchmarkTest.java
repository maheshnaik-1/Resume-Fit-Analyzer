package com.resumeanalyzer.benchmark;

import com.resumeanalyzer.benchmark.Phase316AdversarialBenchmarkRunner.AdversarialCase;
import com.resumeanalyzer.benchmark.Phase316AdversarialBenchmarkRunner.AdversarialDataset;
import com.resumeanalyzer.benchmark.Phase316AdversarialBenchmarkRunner.AdversarialReport;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase316AdversarialBenchmarkTest {

    @Test
    @DisplayName("1. Phase 3.16 adversarial dataset is valid and strictly aligned with SkillCatalog v1.1.0")
    void testDatasetIntegrity() throws Exception {
        Phase316AdversarialBenchmarkRunner runner = new Phase316AdversarialBenchmarkRunner();
        AdversarialDataset dataset = runner.loadDataset();

        assertEquals("1.0.0", dataset.datasetVersion());
        assertEquals(24, dataset.cases().size());

        Set<String> canonical = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        Set<String> ids = new HashSet<>();
        for (AdversarialCase tc : dataset.cases()) {
            assertTrue(ids.add(tc.id()), "Duplicate id: " + tc.id());
            for (String s : tc.expectedResumeSkills()) {
                assertTrue(canonical.contains(s), tc.id() + " unknown skill: " + s);
            }
        }
    }

    @Test
    @DisplayName("2. Phase 3.16 baseline adversarial run is deterministic, preserves invariants, and writes JSON report")
    void testBaselineEvaluationAndInvariants() throws Exception {
        Phase316AdversarialBenchmarkRunner runner = new Phase316AdversarialBenchmarkRunner();
        AdversarialDataset dataset = runner.loadDataset();

        AdversarialReport first = runner.run(dataset);
        AdversarialReport second = runner.run(dataset);

        assertEquals(first, second, "Adversarial benchmark must be strictly deterministic");
        assertEquals("1.1.0", first.catalogVersion());
        assertEquals(76, first.canonicalSkillCount());
        assertEquals(72, first.aliasMappingCount());
        assertEquals(18, first.roleCount());
        assertEquals(18, RoleCatalog.ROLE_SKILLS.size());

        assertEquals(24, first.atsFormulaConsistentCases());
        assertEquals(24, first.atsDeterministicCases());
        assertEquals(24, first.atsInBoundsCases());

        Path out = Path.of("target", "phase316_adversarial_baseline.json");
        runner.writeJsonReport(first, out);
        assertTrue(Files.exists(out));
    }
}
