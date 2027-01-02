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
 * Deterministic, offline PDF compatibility benchmark runner for Phase 3.15.
 * Never persists test PDFs to any database and never modifies production behavior.
 */
public final class Phase315CompatBenchmarkRunner {

    public static final String DATASET_RESOURCE = "/benchmark/phase315_compat_dataset_v1.json";
    public static final String PDF_RESOURCE_DIR = "/benchmark/phase315/pdfs/";

    public record ExpectedRequirement(String category, String label, String level, String status) {
    }

    public record CompatCase(
            String id,
            String file,
            String layout,
            String company,
            String role,
            @JsonProperty("expect_extraction_success") boolean expectExtractionSuccess,
            @JsonProperty("required_extracted_tokens") List<String> requiredExtractedTokens,
            @JsonProperty("forbidden_extracted_tokens") List<String> forbiddenExtractedTokens,
            @JsonProperty("job_description") String jobDescription,
            @JsonProperty("expected_resume_skills") List<String> expectedResumeSkills,
            @JsonProperty("expected_required_skills") List<String> expectedRequiredSkills,
            @JsonProperty("expected_requirements") List<ExpectedRequirement> expectedRequirements,
            @JsonProperty("expected_ats_score") double expectedAtsScore
    ) {
    }

    public record CompatDataset(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("fixed_clock_utc") String fixedClockUtc,
            String description,
            List<CompatCase> cases
    ) {
    }

    public record PrecisionRecallF1(int tp, int fp, int fn, double precision, double recall, double f1) {
    }

    public record CompatFinding(
            @JsonProperty("case_id") String caseId,
            String layout,
            String stage,
            @JsonProperty("error_type") String errorType,
            String detail
    ) {
    }

    public record CompatCaseResult(
            String id,
            String file,
            String layout,
            @JsonProperty("extraction_succeeded") boolean extractionSucceeded,
            @JsonProperty("extracted_chars") int extractedChars,
            @JsonProperty("missing_tokens") List<String> missingTokens,
            @JsonProperty("leaked_tokens") List<String> leakedTokens,
            @JsonProperty("actual_ats_score") Double actualAtsScore,
            @JsonProperty("expected_ats_score") double expectedAtsScore,
            @JsonProperty("extraction_ms") long extractionMs
    ) {
    }

    public record CompatReport(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("catalog_version") String catalogVersion,
            @JsonProperty("canonical_skill_count") int canonicalSkillCount,
            @JsonProperty("alias_mapping_count") int aliasMappingCount,
            @JsonProperty("role_count") int roleCount,
            @JsonProperty("total_pdfs") int totalPdfs,
            @JsonProperty("extraction_succeeded_count") int extractionSucceededCount,
            @JsonProperty("extraction_failed_count") int extractionFailedCount,
            @JsonProperty("token_preservation_rate") double tokenPreservationRate,
            @JsonProperty("resume_skill_metrics") PrecisionRecallF1 resumeSkillMetrics,
            @JsonProperty("jd_required_skill_metrics") PrecisionRecallF1 jdRequiredSkillMetrics,
            @JsonProperty("requirement_extraction_metrics") PrecisionRecallF1 requirementExtractionMetrics,
            @JsonProperty("status_confusion_matrix") Map<String, Map<String, Integer>> statusConfusionMatrix,
            @JsonProperty("ats_formula_consistent_cases") int atsFormulaConsistentCases,
            @JsonProperty("ats_deterministic_cases") int atsDeterministicCases,
            @JsonProperty("ats_in_bounds_cases") int atsInBoundsCases,
            @JsonProperty("layout_failure_counts") Map<String, Integer> layoutFailureCounts,
            @JsonProperty("case_results") List<CompatCaseResult> caseResults,
            List<CompatFinding> findings
    ) {
    }

    private static final List<String> STATUSES = List.of("SATISFIED", "MISSING", "INSUFFICIENT_EVIDENCE");
    private final ObjectMapper objectMapper;

    public Phase315CompatBenchmarkRunner() {
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public CompatDataset loadDataset() throws IOException {
        try (InputStream is = Phase315CompatBenchmarkRunner.class.getResourceAsStream(DATASET_RESOURCE)) {
            if (is == null) {
                throw new IOException("Benchmark dataset resource not found: " + DATASET_RESOURCE);
            }
            return objectMapper.readValue(is, CompatDataset.class);
        }
    }

    private byte[] loadPdfBytes(String filename) throws IOException {
        try (InputStream is = Phase315CompatBenchmarkRunner.class.getResourceAsStream(PDF_RESOURCE_DIR + filename)) {
            if (is == null) {
                throw new IOException("PDF fixture not found: " + filename);
            }
            return is.readAllBytes();
        }
    }

    public CompatReport run(CompatDataset dataset) throws IOException {
        Clock fixedClock = Clock.fixed(Instant.parse(dataset.fixedClockUtc()), ZoneOffset.UTC);
        PdfExtractorService pdfExtractor = new PdfExtractorService();
        ResumeSectionParserService parser = new ResumeSectionParserService();
        SkillEngineService skillEngine = new SkillEngineService(parser);
        AtsScoringService atsScoring = new AtsScoringService();
        RoleMatchingService roleMatching = new RoleMatchingService(skillEngine, atsScoring);
        JobRequirementIntelligenceService reqService = new JobRequirementIntelligenceService(parser, fixedClock);
        AnalysisAssemblyService assembly = new AnalysisAssemblyService(
                parser, skillEngine, atsScoring, roleMatching,
                new SuggestionService(), new ResumeHealthService(), new ResumeImprovementService(), reqService
        );

        int succeeded = 0, failed = 0, totalTokens = 0, preservedTokens = 0;
        int resTp = 0, resFp = 0, resFn = 0;
        int jdTp = 0, jdFp = 0, jdFn = 0;
        int reqTp = 0, reqFp = 0, reqFn = 0;
        int atsFormulaOk = 0, atsDetOk = 0, atsBoundsOk = 0;

        Map<String, Map<String, Integer>> confusion = initConfusionMatrix();
        Map<String, Integer> layoutFailureCounts = new LinkedHashMap<>();
        List<CompatCaseResult> caseResults = new ArrayList<>();
        List<CompatFinding> findings = new ArrayList<>();

        for (CompatCase tc : dataset.cases()) {
            byte[] pdfBytes = loadPdfBytes(tc.file());
            long startNs = System.nanoTime();
            String extracted = null;
            boolean ok = false;
            try {
                extracted = pdfExtractor.extractText(tc.file(), pdfBytes);
                ok = true;
                succeeded++;
            } catch (InvalidFileException | PdfParsingException e) {
                failed++;
                findings.add(new CompatFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "EXTRACTION_FAILED", e.getMessage()));
                layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
            }
            long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

            List<String> missingTokens = new ArrayList<>();
            List<String> leakedTokens = new ArrayList<>();
            Double actualAts = null;

            if (ok) {
                String normText = extracted.replaceAll("\\s+", " ");
                for (String token : tc.requiredExtractedTokens()) {
                    totalTokens++;
                    if (extracted.contains(token) || normText.contains(token)) {
                        preservedTokens++;
                    } else {
                        missingTokens.add(token);
                        findings.add(new CompatFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "MISSING_TOKEN", "Missing: " + token));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
                for (String forbidden : tc.forbiddenExtractedTokens()) {
                    if (extracted.contains(forbidden) || normText.contains(forbidden)) {
                        leakedTokens.add(forbidden);
                        findings.add(new CompatFinding(tc.id(), tc.layout(), "PDF_EXTRACTION", "LEAKED_FORBIDDEN_TOKEN", "Leaked: " + forbidden));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }

                AnalysisResponseDto first = assembly.assembleAnalysis(tc.file(), extracted, tc.jobDescription(), tc.company(), tc.role(), 0.0);
                AnalysisResponseDto second = assembly.assembleAnalysis(tc.file(), extracted, tc.jobDescription(), tc.company(), tc.role(), 0.0);
                actualAts = first.getAtsScore();

                if (Double.compare(first.getAtsScore(), second.getAtsScore()) == 0
                        && first.getJobSkills().equals(second.getJobSkills())
                        && first.getMatchedSkills().equals(second.getMatchedSkills())) {
                    atsDetOk++;
                }
                if (first.getAtsScore() >= 0.0 && first.getAtsScore() <= 100.0) {
                    atsBoundsOk++;
                }
                double formula = atsScoring.calculateFinalAtsScore(first.getMatchedSkills().size(), first.getJobSkills().size());
                if (Double.compare(first.getAtsScore(), formula) == 0) {
                    atsFormulaOk++;
                }

                Set<String> expRes = new LinkedHashSet<>(tc.expectedResumeSkills());
                Set<String> actRes = new LinkedHashSet<>(first.getResumeSummary().getSkills());
                int[] rc = counts(expRes, actRes);
                resTp += rc[0]; resFp += rc[1]; resFn += rc[2];
                for (String s : actRes) {
                    if (!expRes.contains(s)) {
                        findings.add(new CompatFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "RESUME_SKILL_FP", "Unexpected: " + s));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
                for (String s : expRes) {
                    if (!actRes.contains(s)) {
                        findings.add(new CompatFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "RESUME_SKILL_FN", "Missed: " + s));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }

                Set<String> expJd = new LinkedHashSet<>(tc.expectedRequiredSkills());
                Set<String> actJd = new LinkedHashSet<>(first.getJobSkills());
                int[] jc = counts(expJd, actJd);
                jdTp += jc[0]; jdFp += jc[1]; jdFn += jc[2];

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
                int[] qc = counts(expReqs.keySet(), actReqs.keySet());
                reqTp += qc[0]; reqFp += qc[1]; reqFn += qc[2];
                for (Map.Entry<String, String> entry : expReqs.entrySet()) {
                    String key = entry.getKey();
                    if (actReqs.containsKey(key)) {
                        String expSt = entry.getValue();
                        String actSt = actReqs.get(key);
                        confusion.get(expSt).merge(actSt, 1, Integer::sum);
                        if (!expSt.equals(actSt)) {
                            findings.add(new CompatFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "REQ_STATUS_MISMATCH",
                                    key + ": expected " + expSt + " got " + actSt));
                            layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                        }
                    } else {
                        findings.add(new CompatFinding(tc.id(), tc.layout(), "DOWNSTREAM_ANALYSIS", "REQ_FN", "Missed requirement: " + key));
                        layoutFailureCounts.merge(tc.layout(), 1, Integer::sum);
                    }
                }
            }

            caseResults.add(new CompatCaseResult(
                    tc.id(), tc.file(), tc.layout(), ok,
                    extracted != null ? extracted.length() : 0,
                    missingTokens, leakedTokens, actualAts, tc.expectedAtsScore(), elapsedMs
            ));
        }

        double tokenRate = totalTokens == 0 ? 1.0 : round4((double) preservedTokens / totalTokens);
        return new CompatReport(
                dataset.datasetVersion(), dataset.annotationVersion(),
                SkillCatalog.CATALOG_VERSION, SkillCatalog.CANONICAL_SKILLS.size(),
                SkillCatalog.SKILL_ALIASES.size(), RoleCatalog.ROLE_SKILLS.size(),
                dataset.cases().size(), succeeded, failed, tokenRate,
                computePrf(resTp, resFp, resFn), computePrf(jdTp, jdFp, jdFn),
                computePrf(reqTp, reqFp, reqFn), confusion,
                atsFormulaOk, atsDetOk, atsBoundsOk, layoutFailureCounts, caseResults, findings
        );
    }

    public void writeJsonReport(CompatReport report, Path outputPath) throws IOException {
        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }
        objectMapper.writeValue(outputPath.toFile(), report);
    }

    private void addDtos(Map<String, String> map, List<RequirementComparisonDto> list) {
        if (list == null) return;
        for (RequirementComparisonDto dto : list) {
            map.put(dto.category() + "|" + dto.requirementLabel() + "|" + dto.level(), dto.status());
        }
    }

    private int[] counts(Set<String> expected, Set<String> actual) {
        int tp = 0, fp = 0, fn = 0;
        for (String item : actual) {
            if (expected.contains(item)) tp++; else fp++;
        }
        for (String item : expected) {
            if (!actual.contains(item)) fn++;
        }
        return new int[]{tp, fp, fn};
    }

    private Map<String, Map<String, Integer>> initConfusionMatrix() {
        Map<String, Map<String, Integer>> matrix = new LinkedHashMap<>();
        for (String exp : STATUSES) {
            Map<String, Integer> row = new LinkedHashMap<>();
            for (String act : STATUSES) row.put(act, 0);
            matrix.put(exp, row);
        }
        return matrix;
    }

    static PrecisionRecallF1 computePrf(int tp, int fp, int fn) {
        double p = (tp + fp) == 0 ? 1.0 : round4((double) tp / (tp + fp));
        double r = (tp + fn) == 0 ? 1.0 : round4((double) tp / (tp + fn));
        double f1 = (p + r) == 0.0 ? 0.0 : round4((2.0 * p * r) / (p + r));
        return new PrecisionRecallF1(tp, fp, fn, p, r, f1);
    }

    private static double round4(double value) {
        return BigDecimal.valueOf(value).setScale(4, RoundingMode.HALF_EVEN).doubleValue();
    }
}
