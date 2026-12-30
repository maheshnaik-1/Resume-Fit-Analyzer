package com.resumeanalyzer.benchmark;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.RequirementComparisonDto;
import com.resumeanalyzer.service.AnalysisAssemblyService;
import com.resumeanalyzer.service.AtsScoringService;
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
 * Deterministic, offline benchmark runner for Phase 3.12 synthetic validation dataset.
 * Never modifies production behavior, databases, or external services.
 */
public final class Phase312BenchmarkRunner {

    public static final String DATASET_RESOURCE = "/benchmark/phase312_dataset_v1.json";

    public record ExpectedRequirement(String category, String label, String level, String status) {
    }

    public record BenchmarkCase(
            String id,
            String title,
            String category,
            String company,
            String role,
            String notes,
            @JsonProperty("resume_text") String resumeText,
            @JsonProperty("job_description") String jobDescription,
            @JsonProperty("expected_resume_skills") List<String> expectedResumeSkills,
            @JsonProperty("expected_required_skills") List<String> expectedRequiredSkills,
            @JsonProperty("expected_preferred_skills") List<String> expectedPreferredSkills,
            @JsonProperty("expected_requirements") List<ExpectedRequirement> expectedRequirements,
            @JsonProperty("expected_ats_score") double expectedAtsScore
    ) {
    }

    public record BenchmarkDataset(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("fixed_clock_utc") String fixedClockUtc,
            String description,
            @JsonProperty("annotation_rules") List<String> annotationRules,
            List<BenchmarkCase> cases
    ) {
    }

    public record PrecisionRecallF1(int tp, int fp, int fn, double precision, double recall, double f1) {
    }

    public record BenchmarkError(
            @JsonProperty("case_id") String caseId,
            @JsonProperty("root_cause") String rootCause,
            String severity,
            String detail
    ) {
    }

    public record BenchmarkReport(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("catalog_version") String catalogVersion,
            @JsonProperty("canonical_skill_count") int canonicalSkillCount,
            @JsonProperty("alias_mapping_count") int aliasMappingCount,
            @JsonProperty("role_count") int roleCount,
            @JsonProperty("total_cases") int totalCases,
            @JsonProperty("resume_skill_metrics") PrecisionRecallF1 resumeSkillMetrics,
            @JsonProperty("jd_required_skill_metrics") PrecisionRecallF1 jdRequiredSkillMetrics,
            @JsonProperty("jd_preferred_skill_metrics") PrecisionRecallF1 jdPreferredSkillMetrics,
            @JsonProperty("requirement_extraction_metrics") PrecisionRecallF1 requirementExtractionMetrics,
            @JsonProperty("status_confusion_matrix") Map<String, Map<String, Integer>> statusConfusionMatrix,
            @JsonProperty("status_class_metrics") Map<String, PrecisionRecallF1> statusClassMetrics,
            @JsonProperty("ats_formula_consistent_cases") int atsFormulaConsistentCases,
            @JsonProperty("ats_deterministic_cases") int atsDeterministicCases,
            @JsonProperty("ats_in_bounds_cases") int atsInBoundsCases,
            List<BenchmarkError> errors
    ) {
    }

    private static final List<String> STATUSES = List.of("SATISFIED", "MISSING", "INSUFFICIENT_EVIDENCE");

    private final ObjectMapper objectMapper;

    public Phase312BenchmarkRunner() {
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public BenchmarkDataset loadDataset() throws IOException {
        try (InputStream is = Phase312BenchmarkRunner.class.getResourceAsStream(DATASET_RESOURCE)) {
            if (is == null) {
                throw new IOException("Benchmark dataset resource not found: " + DATASET_RESOURCE);
            }
            return objectMapper.readValue(is, BenchmarkDataset.class);
        }
    }

    public BenchmarkReport run(BenchmarkDataset dataset) {
        Clock fixedClock = Clock.fixed(Instant.parse(dataset.fixedClockUtc()), ZoneOffset.UTC);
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

        int resTp = 0, resFp = 0, resFn = 0;
        int jdReqTp = 0, jdReqFp = 0, jdReqFn = 0;
        int jdPrefTp = 0, jdPrefFp = 0, jdPrefFn = 0;
        int reqExtTp = 0, reqExtFp = 0, reqExtFn = 0;

        Map<String, Map<String, Integer>> confusion = initConfusionMatrix();
        int atsFormulaOk = 0;
        int atsDeterministicOk = 0;
        int atsInBoundsOk = 0;
        List<BenchmarkError> errors = new ArrayList<>();

        for (BenchmarkCase tc : dataset.cases()) {
            AnalysisResponseDto first = assembly.assembleAnalysis(
                    tc.id() + ".pdf",
                    tc.resumeText(),
                    tc.jobDescription(),
                    tc.company(),
                    tc.role(),
                    0.0
            );
            AnalysisResponseDto second = assembly.assembleAnalysis(
                    tc.id() + ".pdf",
                    tc.resumeText(),
                    tc.jobDescription(),
                    tc.company(),
                    tc.role(),
                    0.0
            );

            // Determinism & bounds & Option B formula invariants
            if (Double.compare(first.getAtsScore(), second.getAtsScore()) == 0
                    && first.getJobSkills().equals(second.getJobSkills())
                    && first.getMatchedSkills().equals(second.getMatchedSkills())) {
                atsDeterministicOk++;
            } else {
                errors.add(new BenchmarkError(tc.id(), "NON_DETERMINISM", "CRITICAL", "Repeated execution produced differing outputs"));
            }

            if (first.getAtsScore() >= 0.0 && first.getAtsScore() <= 100.0) {
                atsInBoundsOk++;
            } else {
                errors.add(new BenchmarkError(tc.id(), "ATS_OUT_OF_BOUNDS", "CRITICAL", "ATS score outside [0, 100]: " + first.getAtsScore()));
            }

            double expectedFormulaScore = atsScoring.calculateFinalAtsScore(
                    first.getMatchedSkills().size(),
                    first.getJobSkills().size()
            );
            if (Double.compare(first.getAtsScore(), expectedFormulaScore) == 0) {
                atsFormulaOk++;
            } else {
                errors.add(new BenchmarkError(tc.id(), "ATS_FORMULA_MISMATCH", "CRITICAL",
                        "Expected " + expectedFormulaScore + " got " + first.getAtsScore()));
            }

            // 1. Resume skills
            Set<String> expRes = new LinkedHashSet<>(tc.expectedResumeSkills());
            Set<String> actRes = new LinkedHashSet<>(first.getResumeSummary().getSkills());
            int[] resCounts = counts(expRes, actRes);
            resTp += resCounts[0];
            resFp += resCounts[1];
            resFn += resCounts[2];
            recordSetErrors(errors, tc.id(), "RESUME_SKILL", expRes, actRes);

            // 2. JD required skills
            Set<String> expJdReq = new LinkedHashSet<>(tc.expectedRequiredSkills());
            Set<String> actJdReq = new LinkedHashSet<>(first.getJobSkills());
            int[] jdReqCounts = counts(expJdReq, actJdReq);
            jdReqTp += jdReqCounts[0];
            jdReqFp += jdReqCounts[1];
            jdReqFn += jdReqCounts[2];
            recordSetErrors(errors, tc.id(), "JD_REQUIRED_SKILL", expJdReq, actJdReq);

            // 3. JD preferred skills
            Set<String> expJdPref = new LinkedHashSet<>(tc.expectedPreferredSkills());
            Set<String> actJdPref = new LinkedHashSet<>(skillEngine.extractJobDescriptionSkills(tc.jobDescription()).preferredSkills());
            int[] jdPrefCounts = counts(expJdPref, actJdPref);
            jdPrefTp += jdPrefCounts[0];
            jdPrefFp += jdPrefCounts[1];
            jdPrefFn += jdPrefCounts[2];
            recordSetErrors(errors, tc.id(), "JD_PREFERRED_SKILL", expJdPref, actJdPref);

            // 4. Non-skill requirement extraction & comparison status matrix
            Map<String, String> expectedReqStatus = new LinkedHashMap<>();
            for (ExpectedRequirement er : tc.expectedRequirements()) {
                expectedReqStatus.put(er.category() + "|" + er.label() + "|" + er.level(), er.status());
            }

            Map<String, String> actualReqStatus = new LinkedHashMap<>();
            if (first.getRequirementAnalysis() != null) {
                addDtos(actualReqStatus, first.getRequirementAnalysis().experience());
                addDtos(actualReqStatus, first.getRequirementAnalysis().education());
                addDtos(actualReqStatus, first.getRequirementAnalysis().certifications());
            }

            int[] reqCounts = counts(expectedReqStatus.keySet(), actualReqStatus.keySet());
            reqExtTp += reqCounts[0];
            reqExtFp += reqCounts[1];
            reqExtFn += reqCounts[2];
            recordSetErrors(errors, tc.id(), "REQ_EXTRACTION", expectedReqStatus.keySet(), actualReqStatus.keySet());

            for (Map.Entry<String, String> entry : expectedReqStatus.entrySet()) {
                String key = entry.getKey();
                if (actualReqStatus.containsKey(key)) {
                    String expStatus = entry.getValue();
                    String actStatus = actualReqStatus.get(key);
                    confusion.get(expStatus).merge(actStatus, 1, Integer::sum);
                    if (!expStatus.equals(actStatus)) {
                        errors.add(new BenchmarkError(tc.id(), "REQ_STATUS_MISMATCH", "HIGH",
                                key + ": expected " + expStatus + " but got " + actStatus));
                    }
                }
            }
        }

        Map<String, PrecisionRecallF1> statusMetrics = computePerClassMetrics(confusion);

        return new BenchmarkReport(
                dataset.datasetVersion(),
                dataset.annotationVersion(),
                SkillCatalog.CATALOG_VERSION,
                SkillCatalog.CANONICAL_SKILLS.size(),
                SkillCatalog.SKILL_ALIASES.size(),
                RoleCatalog.ROLE_SKILLS.size(),
                dataset.cases().size(),
                computePrf(resTp, resFp, resFn),
                computePrf(jdReqTp, jdReqFp, jdReqFn),
                computePrf(jdPrefTp, jdPrefFp, jdPrefFn),
                computePrf(reqExtTp, reqExtFp, reqExtFn),
                confusion,
                statusMetrics,
                atsFormulaOk,
                atsDeterministicOk,
                atsInBoundsOk,
                errors
        );
    }

    public void writeJsonReport(BenchmarkReport report, Path outputPath) throws IOException {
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

    private void recordSetErrors(List<BenchmarkError> errors, String caseId, String prefix, Set<String> expected, Set<String> actual) {
        for (String item : actual) {
            if (!expected.contains(item)) {
                String severity = "JD_REQUIRED_SKILL".equals(prefix) ? "MEDIUM" : "LOW";
                errors.add(new BenchmarkError(caseId, prefix + "_FALSE_POSITIVE", severity, "Unexpected: " + item));
            }
        }
        for (String item : expected) {
            if (!actual.contains(item)) {
                String severity = "REQ_EXTRACTION".equals(prefix) ? "HIGH" : "MEDIUM";
                errors.add(new BenchmarkError(caseId, prefix + "_FALSE_NEGATIVE", severity, "Missed: " + item));
            }
        }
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
        Phase312BenchmarkRunner runner = new Phase312BenchmarkRunner();
        BenchmarkDataset dataset = runner.loadDataset();
        BenchmarkReport report = runner.run(dataset);
        Path output = args.length > 0
                ? Path.of(args[0])
                : Path.of("target", "phase312_benchmark_results.json");
        runner.writeJsonReport(report, output);
        System.out.println("Wrote benchmark report to: " + output.toAbsolutePath());
    }
}
