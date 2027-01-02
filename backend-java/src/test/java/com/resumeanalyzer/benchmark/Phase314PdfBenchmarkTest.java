package com.resumeanalyzer.benchmark;

import com.resumeanalyzer.benchmark.Phase314PdfBenchmarkRunner.CaseResult;
import com.resumeanalyzer.benchmark.Phase314PdfBenchmarkRunner.PdfBenchmarkCase;
import com.resumeanalyzer.benchmark.Phase314PdfBenchmarkRunner.PdfBenchmarkDataset;
import com.resumeanalyzer.benchmark.Phase314PdfBenchmarkRunner.PdfBenchmarkReport;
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
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class Phase314PdfBenchmarkTest {

    @Test
    @DisplayName("1. All 13 PDF fixture resources exist and ground-truth skills belong to SkillCatalog v1.1.0")
    void testFixturesAndAnnotationsValid() throws Exception {
        Phase314PdfBenchmarkRunner runner = new Phase314PdfBenchmarkRunner();
        PdfBenchmarkDataset dataset = runner.loadDataset();

        assertEquals("1.0.0", dataset.datasetVersion());
        assertEquals("1.0.0", dataset.annotationVersion());
        assertEquals(13, dataset.cases().size());

        Set<String> canonical = new HashSet<>(SkillCatalog.CANONICAL_SKILLS);
        Set<String> ids = new HashSet<>();
        for (PdfBenchmarkCase tc : dataset.cases()) {
            assertTrue(ids.add(tc.id()), "Duplicate case id: " + tc.id());
            assertNotNull(Phase314PdfBenchmarkTest.class.getResourceAsStream(
                    Phase314PdfBenchmarkRunner.PDF_RESOURCE_DIR + tc.file()
            ), "Missing fixture PDF resource: " + tc.file());
            for (String s : tc.expectedResumeSkills()) {
                assertTrue(canonical.contains(s), tc.id() + " unknown resume skill: " + s);
            }
            for (String s : tc.expectedRequiredSkills()) {
                assertTrue(canonical.contains(s), tc.id() + " unknown required skill: " + s);
            }
        }
    }

    @Test
    @DisplayName("2. PDF extraction handles all 11 extractable layouts, multi-page, and Unicode, and rejects scanned & corrupted PDFs")
    void testExtractionAndNegativeFixtures() throws Exception {
        Phase314PdfBenchmarkRunner runner = new Phase314PdfBenchmarkRunner();
        PdfBenchmarkDataset dataset = runner.loadDataset();
        PdfBenchmarkReport report = runner.run(dataset);

        assertEquals(13, report.totalPdfs());
        assertEquals(11, report.expectedExtractablePdfs());
        assertEquals(11, report.extractionSucceededCount());
        assertEquals(2, report.extractionFailedCount());
        assertEquals(2, report.expectedFailureHandledCount());

        for (CaseResult cr : report.caseResults()) {
            assertEquals(cr.expectedExtractionSuccess(), cr.extractionSucceeded(),
                    cr.id() + " extraction outcome mismatch");
            if (cr.expectedExtractionSuccess()) {
                assertTrue(cr.extractedChars() >= 10, cr.id() + " extracted too few chars");
            } else {
                assertNotNull(cr.extractionError(), cr.id() + " missing safe error message");
                assertFalse(cr.extractionError().contains("Exception"), cr.id() + " leaked exception name");
            }
        }

        // Write machine-readable JSON artifact for Phase 3.14 report
        Path out = Path.of("target", "phase314_pdf_benchmark_results.json");
        runner.writeJsonReport(report, out);
        assertTrue(Files.exists(out));
    }

    @Test
    @DisplayName("3. End-to-end PDF benchmark is strictly deterministic and preserves ATS Option B & catalog invariants")
    void testDeterminismAndInvariants() throws Exception {
        Phase314PdfBenchmarkRunner runner = new Phase314PdfBenchmarkRunner();
        PdfBenchmarkDataset dataset = runner.loadDataset();

        PdfBenchmarkReport first = runner.run(dataset);
        PdfBenchmarkReport second = runner.run(dataset);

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

        assertEquals(11, first.atsFormulaConsistentCases());
        assertEquals(11, first.atsDeterministicCases());
        assertEquals(11, first.atsInBoundsCases());
    }
}
