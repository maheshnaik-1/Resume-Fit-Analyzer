package com.resumeanalyzer.benchmark;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.RequirementComparisonDto;
import com.resumeanalyzer.exception.InvalidFileException;
import com.resumeanalyzer.exception.PdfParsingException;
import com.resumeanalyzer.service.AnalysisAssemblyService;
import com.resumeanalyzer.service.AtsScoringService;
import com.resumeanalyzer.service.PdfExtractorService;
import com.resumeanalyzer.service.ResumeHealthService;
import com.resumeanalyzer.service.ResumeImprovementService;
import com.resumeanalyzer.service.ResumeSectionParserService;
import com.resumeanalyzer.service.RoleMatchingService;
import com.resumeanalyzer.service.SkillEngineService;
import com.resumeanalyzer.service.SuggestionService;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Deterministic, offline PDF extraction and end-to-end analysis benchmark runner for Phase 3.14.
 * Never persists test PDFs to any database and never modifies production behavior.
 */
public final class Phase314PdfBenchmarkRunner {

    public static final String DATASET_RESOURCE = "/benchmark/phase314_pdf_dataset_v1.json";
    public static final String PDF_RESOURCE_DIR = "/benchmark/phase314/pdfs/";

    public record ExpectedRequirement(String category, String label, String level, String status) {
    }

    public record PdfBenchmarkCase(
            String id,
            String file,
            String layout,
            String company,
            String role,
            @JsonProperty("expect_extraction_success") boolean expectExtractionSuccess,
            @JsonProperty("required_extracted_tokens") List<String> requiredExtractedTokens,
            @JsonProperty("job_description") String jobDescription,
            @JsonProperty("expected_resume_skills") List<String> expectedResumeSkills,
            @JsonProperty("expected_required_skills") List<String> expectedRequiredSkills,
            @JsonProperty("expected_requirements") List<ExpectedRequirement> expectedRequirements,
            @JsonProperty("expected_ats_score") double expectedAtsScore
    ) {
    }

    public record PdfBenchmarkDataset(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("fixed_clock_utc") String fixedClockUtc,
            String description,
            @JsonProperty("annotation_rules") List<String> annotationRules,
            List<PdfBenchmarkCase> cases
    ) {
    }

    public record PrecisionRecallF1(int tp, int fp, int fn, double precision, double recall, double f1) {
    }

    public record LayoutFinding(
            @JsonProperty("case_id") String caseId,
            String layout,
            String stage,
            @JsonProperty("error_type") String errorType,
            String detail
    ) {
    }

    public record CaseResult(
            String id,
            String file,
            String layout,
            @JsonProperty("extraction_succeeded") boolean extractionSucceeded,
            @JsonProperty("expected_extraction_success") boolean expectedExtractionSuccess,
            @JsonProperty("extraction_error") String extractionError,
            @JsonProperty("extracted_chars") int extractedChars,
            @JsonProperty("missing_tokens") List<String> missingTokens,
            @JsonProperty("actual_ats_score") Double actualAtsScore,
            @JsonProperty("expected_ats_score") double expectedAtsScore,
            @JsonProperty("extraction_ms") long extractionMs
    ) {
    }

    public record PdfBenchmarkReport(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("catalog_version") String catalogVersion,
            @JsonProperty("canonical_skill_count") int canonicalSkillCount,
            @JsonProperty("alias_mapping_count") int aliasMappingCount,
            @JsonProperty("role_count") int roleCount,
            @JsonProperty("total_pdfs") int totalPdfs,
            @JsonProperty("expected_extractable_pdfs") int expectedExtractablePdfs,
            @JsonProperty("extraction_succeeded_count") int extractionSucceededCount,
            @JsonProperty("extraction_failed_count") int extractionFailedCount,
            @JsonProperty("expected_failure_handled_count") int expectedFailureHandledCount,
            @JsonProperty("token_preservation_rate") double tokenPreservationRate,
            @JsonProperty("resume_skill_metrics") PrecisionRecallF1 resumeSkillMetrics,
            @JsonProperty("jd_required_skill_metrics") PrecisionRecallF1 jdRequiredSkillMetrics,
            @JsonProperty("requirement_extraction_metrics") PrecisionRecallF1 requirementExtractionMetrics,
            @JsonProperty("status_confusion_matrix") Map<String, Map<String, Integer>> statusConfusionMatrix,
            @JsonProperty("status_class_metrics") Map<String, PrecisionRecallF1> statusClassMetrics,
            @JsonProperty("ats_formula_consistent_cases") int atsFormulaConsistentCases,
            @JsonProperty("ats_deterministic_cases") int atsDeterministicCases,
            @JsonProperty("ats_in_bounds_cases") int atsInBoundsCases,
            @JsonProperty("layout_failure_counts") Map<String, Integer> layoutFailureCounts,
            @JsonProperty("case_results") List<CaseResult> caseResults,
            List<LayoutFinding> findings
    ) {
    }

    private static final List<String> STATUSES = List.of("SATISFIED", "MISSING", "INSUFFICIENT_EVIDENCE");
    private final ObjectMapper objectMapper;

    public Phase314PdfBenchmarkRunner() {
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public PdfBenchmarkDataset loadDataset() throws IOException {
        try (InputStream is = Phase314PdfBenchmarkRunner.class.getResourceAsStream(DATASET_RESOURCE)) {
            if (is == null) {
                throw new IOException("Benchmark dataset resource not found: " + DATASET_RESOURCE);
            }
            return objectMapper.readValue(is, PdfBenchmarkDataset.class);
        }
    }

    private byte[] loadPdfBytes(String filename) throws IOException {
        String resourcePath = PDF_RESOURCE_DIR + filename;
        try (InputStream is = Phase314PdfBenchmarkRunner.class.getResourceAsStream(resourcePath)) {
            if (is == null) {
                throw new IOException("PDF fixture not found: " + resourcePath);
            }
            return is.readAllBytes();
        }
    }

    public PdfBenchmarkReport run(PdfBenchmarkDataset dataset) throws IOException {
        Clock fixedClock = Clock.fixed(Instant.parse(dataset.fixedClockUtc()), ZoneOffset.UTC);
        PdfExtractorService pdfExtractor = new PdfExtractorService();
        ResumeSectionParserService parser = new ResumeSectionParserService();
        SkillEngineService skillEngine = new SkillEngineService(parser);
        AtsScoringService atsScoring = new AtsScoringService();
        RoleMatchingService roleMatching = new RoleMatchingService(skillEngine, atsScoring);
        JobRequirementIntelligenceService reqService = new JobRequirementIntelligenceService(parser, fixedClock);
        AnalysisAssemblyService assembly = new AnalysisAssemblyService(
                parser,
                skillEngine,
                atsScoring,
                roleMatching,
                new SuggestionService(),
                new ResumeHealthService(),
                new ResumeImprovementService(),
                reqService
        );

        int expectedExtractable = 0;
        int extractionSucceeded = 0;
        int extractionFailed = 0;
        int expectedFailureHandled = 0;
        int totalTokens = 0;
        int preservedTokens = 0;

        int resTp = 0, resFp = 0, resFn = 0;
        int jdReqTp = 0, jdReqFp = 0, jdReqFn = 0;
        int reqExtTp = 0, reqExtFp = 0, reqExtFn = 0;
        int atsFormulaOk = 0;
        int atsDeterministicOk = 0;
        int atsInBoundsOk = 0;

        Map<String, Map<String, Integer>> confusion = initConfusionMatrix();
        Map<String, Integer> layoutFailureCounts = new LinkedHashMap<>();
        List<CaseResult> caseResults = new ArrayList<>();
        List<LayoutFinding> findings = new ArrayList<>();

        for (PdfBenchmarkCase tc : dataset.cases()) {
            byte[] pdfBytes = loadPdfBytes(tc.file());
            long startNs = System.nanoTime();
            String extractedText = null;
            String extractionError = null;
            boolean ok = false;

            try {
                extractedText = pdfExtractor.extractText(tc.file(), pdfBytes);
                ok = true;
            } catch (InvalidFileException | PdfParsingException e) {
                extractionError = e.getMessage();
            }
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

            if (tc.expectExtractionSuccess()) {
                expectedExtractable++;
            }

            if (ok) {
                extractionSucceeded++;
                if (!tc.expectExtractionSuccess()) {
                    findings.add(new LayoutFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "UNEXPECTED_EXTRACTION_SUCCESS",
                            "Expected failure but extracted " + extractedText.length() + " chars"));
                    layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                }
            } else {
                extractionFailed++;
                if (!tc.expectExtractionSuccess()) {
                    expectedFailureHandled++;
                } else {
                    findings.add(new LayoutFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "EXTRACTION_FAILED",
                            extractionError));
                    layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                }
            }

            List<String> missingTokens = new ArrayList<>();
            if (tc.expectExtractionSuccess() && ok) {
                String normalizedExtracted = extractedText.replaceAll("\\s+", " ");
                for (String token : tc.requiredExtractedTokens()) {
                    totalTokens++;
                    if (extractedText.contains(token) || normalizedExtracted.contains(token)) {
                        preservedTokens++;
                    } else {
                        missingTokens.add(token);
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "MISSING_EXTRACTED_TOKEN",
                                "Token missing after PDF extraction: " + token));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
            }

            Double actualAts = null;
            if (tc.expectExtractionSuccess() && ok) {
                AnalysisResponseDto first = assembly.assembleAnalysis(
                        tc.file(), extractedText, tc.jobDescription(), tc.company(), tc.role(), 0.0
                );
                AnalysisResponseDto second = assembly.assembleAnalysis(
                        tc.file(), extractedText, tc.jobDescription(), tc.company(), tc.role(), 0.0
                );
                actualAts = first.getAtsScore();

                if (Double.compare(first.getAtsScore(), second.getAtsScore()) == 0
                        && first.getJobSkills().equals(second.getJobSkills())
                        && first.getMatchedSkills().equals(second.getMatchedSkills())) {
                    atsDeterministicOk++;
                } else {
                    findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "NON_DETERMINISM",
                            "Repeated execution produced differing outputs"));
                }

                if (first.getAtsScore() >= 0.0 && first.getAtsScore() <= 100.0) {
                    atsInBoundsOk++;
                }

                double formula = atsScoring.calculateFinalAtsScore(first.getMatchedSkills().size(), first.getJobSkills().size());
                if (Double.compare(first.getAtsScore(), formula) == 0) {
                    atsFormulaOk++;
                }

                // Resume skills
                Set<String> expRes = new LinkedHashSet<>(tc.expectedResumeSkills());
                Set<String> actRes = new LinkedHashSet<>(first.getResumeSummary().getSkills());
                int[] resCounts = counts(expRes, actRes);
                resTp += resCounts[0];
                resFp += resCounts[1];
                resFn += resCounts[2];
                for (String s : actRes) {
                    if (!expRes.contains(s)) {
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "RESUME_SKILL_FP", "Unexpected: " + s));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
                for (String s : expRes) {
                    if (!actRes.contains(s)) {
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "RESUME_SKILL_FN", "Missed: " + s));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }

                // JD required skills
                Set<String> expJd = new LinkedHashSet<>(tc.expectedRequiredSkills());
                Set<String> actJd = new LinkedHashSet<>(first.getJobSkills());
                int[] jdCounts = counts(expJd, actJd);
                jdReqTp += jdCounts[0];
                jdReqFp += jdCounts[1];
                jdReqFn += jdCounts[2];
                for (String s : actJd) {
                    if (!expJd.contains(s)) {
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "JD_SKILL_FP", "Unexpected: " + s));
                    }
                }
                for (String s : expJd) {
                    if (!actJd.contains(s)) {
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "JD_SKILL_FN", "Missed: " + s));
                    }
                }

                // Requirements & status matrix
                Map<String, String> expReqs = new LinkedHashMap<>();
                for (ExpectedRequirement er : tc.expectedRequirements()) {
                    expReqs.put(er.category() + "|" + er.label() + "|" + er.level(), er.status());
                }
                Map<String, String> actReqs = new LinkedHashMap<>();
                if (first.getRequirementAnalysis() != null) {
                    addDtos(actReqs, first.getRequirementAnalysis().experience());
                    addDtos(actReqs, first.getRequirementAnalysis().education());
                    addDtos(actReqs, first.getRequirementAnalysis().certifications());
                }
                int[] reqCounts = counts(expReqs.keySet(), actReqs.keySet());
                reqExtTp += reqCounts[0];
                reqExtFp += reqCounts[1];
                reqExtFn += reqCounts[2];
                for (Map.Entry<String, String> entry : expReqs.entrySet()) {
                    String key = entry.getKey();
                    if (actReqs.containsKey(key)) {
                        String expSt = entry.getValue();
                        String actSt = actReqs.get(key);
                        confusion.get(expSt).merge(actSt, 1, Integer::sum);
                        if (!expSt.equals(actSt)) {
                            findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "REQ_STATUS_MISMATCH",
                                    key + ": expected " + expSt + " got " + actSt));
                            layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                        }
                    } else {
                        findings.add(new LayoutFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "REQ_FN",
                                "Missed requirement: " + key));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
            }

            caseResults.add(new CaseResult(
                    tc.id(),
                    tc.file(),
                    tc.layout(),
                    ok,
                    tc.expectExtractionSuccess(),
                    extractionError,
                    extractedText != null ? extractedText.length() : 0,
                    missingTokens,
                    actualAts,
                    tc.expectedAtsScore(),
                    elapsedMs
            ));
        }

        double tokenRate = totalTokens == 0 ? 1.0 : round4((double) preservedTokens / totalTokens);

        return new PdfBenchmarkReport(
                dataset.datasetVersion(),
                dataset.annotationVersion(),
                SkillCatalog.CATALOG_VERSION,
                SkillCatalog.CANONICAL_SKILLS.size(),
                SkillCatalog.SKILL_ALIASES.size(),
                RoleCatalog.ROLE_SKILLS.size(),
                dataset.cases().size(),
                expectedExtractable,
                extractionSucceeded,
                extractionFailed,
                expectedFailureHandled,
                tokenRate,
                computePrf(resTp, resFp, resFn),
                computePrf(jdReqTp, jdReqFp, jdReqFn),
                computePrf(reqExtTp, reqExtFp, reqExtFn),
                confusion,
                computePerClassMetrics(confusion),
                atsFormulaOk,
                atsDeterministicOk,
                atsInBoundsOk,
                layoutFailureCounts,
                caseResults,
                findings
        );
    }

    public void writeJsonReport(PdfBenchmarkReport report, Path outputPath) throws IOException {
        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        objectMapper.writeValue(outputPath.toFile(), report);
    }

    private void addDtos(Map<String, String> map, List<RequirementComparisonDto> list) {
        if (list == null) {
            return;
        }
        for (RequirementComparisonDto dto : list) {
            map.put(dto.category() + "|" + dto.requirementLabel() + "|" + dto.level(), dto.status());
        }
    }

    private int[] counts(Set<String> expected, Set<String> actual) {
        int tp = 0, fp = 0, fn = 0;
        for (String item : actual) {
            if (expected.contains(item)) {
                tp++;
            } else {
                fp++;
            }
        }
        for (String item : expected) {
            if (!actual.contains(item)) {
                fn++;
            }
        }
        return new int[]{tp, fp, fn};
    }

    private Map<String, Map<String, Integer>> initConfusionMatrix() {
        Map<String, Map<String, Integer>> matrix = new LinkedHashMap<>();
        for (String exp : STATUSES) {
            Map<String, Integer> row = new LinkedHashMap<>();
            for (String act : STATUSES) {
                row.put(act, 0);
            }
            matrix.put(exp, row);
        }
        return matrix;
    }

    private Map<String, PrecisionRecallF1> computePerClassMetrics(Map<String, Map<String, Integer>> matrix) {
        Map<String, PrecisionRecallF1> out = new LinkedHashMap<>();
        for (String cls : STATUSES) {
            int tp = matrix.get(cls).get(cls);
            int fn = 0;
            for (String act : STATUSES) {
                if (!act.equals(cls)) {
                    fn += matrix.get(cls).get(act);
                }
            }
            int fp = 0;
            for (String exp : STATUSES) {
                if (!exp.equals(cls)) {
                    fp += matrix.get(exp).get(cls);
                }
            }
            out.put(cls, computePrf(tp, fp, fn));
        }
        return out;
    }

    static PrecisionRecallF1 computePrf(int tp, int fp, int fn) {
        double precision = (tp + fp) == 0 ? 1.0 : round4((double) tp / (tp + fp));
        double recall = (tp + fn) == 0 ? 1.0 : round4((double) tp / (tp + fn));
        double f1 = (precision + recall) == 0.0 ? 0.0 : round4((2.0 * precision * recall) / (precision + recall));
        return new PrecisionRecallF1(tp, fp, fn, precision, recall, f1);
    }

    private static double round4(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_EVEN).doubleValue();
    }

    public static void main(String[] args) throws IOException {
        Phase314PdfBenchmarkRunner runner = new Phase314PdfBenchmarkRunner();
        PdfBenchmarkDataset dataset = runner.loadDataset();
        PdfBenchmarkReport report = runner.run(dataset);
        Path output = args.length > 0 ? Path.of(args[0]) : Path.of("target", "phase314_pdf_benchmark_results.json");
        runner.writeJsonReport(report, output);
        System.out.println("Wrote Phase 3.14 PDF benchmark report to: " + output.toAbsolutePath());
    }
}
