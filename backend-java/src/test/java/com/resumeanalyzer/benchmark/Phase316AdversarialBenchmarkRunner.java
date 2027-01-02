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
 * Deterministic adversarial validation runner for Phase 3.16.
 * Read-only against production services; never persists to SQLite.
 */
public final class Phase316AdversarialBenchmarkRunner {

    public static final String DATASET_RESOURCE = "/benchmark/phase316_adversarial_dataset_v1.json";

    public record ExpectedRequirement(String category, String label, String level, String status) {
    }

    public record AdversarialCase(
            String id,
            String scenario,
            String rationale,
            String company,
            String role,
            @JsonProperty("resume_text") String resumeText,
            @JsonProperty("job_description") String jobDescription,
            @JsonProperty("expected_resume_skills") List<String> expectedResumeSkills,
            @JsonProperty("expected_requirements") List<ExpectedRequirement> expectedRequirements,
            @JsonProperty("expected_ats_score") double expectedAtsScore
    ) {
    }

    public record AdversarialDataset(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("fixed_clock_utc") String fixedClockUtc,
            String description,
            List<AdversarialCase> cases
    ) {
    }

    public record PrecisionRecallF1(int tp, int fp, int fn, double precision, double recall, double f1) {
    }

    public record AdversarialFinding(
            @JsonProperty("case_id") String caseId,
            String scenario,
            String category,
            String detail
    ) {
    }

    public record AdversarialReport(
            @JsonProperty("dataset_version") String datasetVersion,
            @JsonProperty("annotation_version") String annotationVersion,
            @JsonProperty("catalog_version") String catalogVersion,
            @JsonProperty("canonical_skill_count") int canonicalSkillCount,
            @JsonProperty("alias_mapping_count") int aliasMappingCount,
            @JsonProperty("role_count") int roleCount,
            @JsonProperty("total_cases") int totalCases,
            @JsonProperty("resume_skill_metrics") PrecisionRecallF1 resumeSkillMetrics,
            @JsonProperty("experience_correct") int experienceCorrect,
            @JsonProperty("experience_total") int experienceTotal,
            @JsonProperty("certification_correct") int certificationCorrect,
            @JsonProperty("certification_total") int certificationTotal,
            @JsonProperty("education_correct") int educationCorrect,
            @JsonProperty("education_total") int educationTotal,
            @JsonProperty("status_confusion_matrix") Map<String, Map<String, Integer>> statusConfusionMatrix,
            @JsonProperty("ats_formula_consistent_cases") int atsFormulaConsistentCases,
            @JsonProperty("ats_deterministic_cases") int atsDeterministicCases,
            @JsonProperty("ats_in_bounds_cases") int atsInBoundsCases,
            List<AdversarialFinding> findings
    ) {
    }

    private static final List<String> STATUSES = List.of("SATISFIED", "MISSING", "INSUFFICIENT_EVIDENCE");
    private final ObjectMapper objectMapper;

    public Phase316AdversarialBenchmarkRunner() {
        this.objectMapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    }

    public AdversarialDataset loadDataset() throws IOException {
        try (InputStream is = Phase316AdversarialBenchmarkRunner.class.getResourceAsStream(DATASET_RESOURCE)) {
            if (is == null) {
                throw new IOException("Dataset not found: " + DATASET_RESOURCE);
            }
            return objectMapper.readValue(is, AdversarialDataset.class);
        }
    }

    public AdversarialReport run(AdversarialDataset dataset) {
        Clock fixedClock = Clock.fixed(Instant.parse(dataset.fixedClockUtc()), ZoneOffset.UTC);
        ResumeSectionParserService parser = new ResumeSectionParserService();
        SkillEngineService skillEngine = new SkillEngineService(parser);
        AtsScoringService atsScoring = new AtsScoringService();
        RoleMatchingService roleMatching = new RoleMatchingService(skillEngine, atsScoring);
        JobRequirementIntelligenceService reqService = new JobRequirementIntelligenceService(parser, fixedClock);
        AnalysisAssemblyService assembly = new AnalysisAssemblyService(
                parser, skillEngine, atsScoring, roleMatching,
                new SuggestionService(), new ResumeHealthService(), new ResumeImprovementService(), reqService
        );

        int resTp = 0, resFp = 0, resFn = 0;
        int expOk = 0, expTotal = 0;
        int certOk = 0, certTotal = 0;
        int eduOk = 0, eduTotal = 0;
        int atsFormulaOk = 0, atsDetOk = 0, atsBoundsOk = 0;

        Map<String, Map<String, Integer>> confusion = initConfusionMatrix();
        List<AdversarialFinding> findings = new ArrayList<>();

        for (AdversarialCase tc : dataset.cases()) {
            AnalysisResponseDto first = assembly.assembleAnalysis(
                    tc.id() + ".pdf", tc.resumeText(), tc.jobDescription(), tc.company(), tc.role(), 0.0
            );
            AnalysisResponseDto second = assembly.assembleAnalysis(
                    tc.id() + ".pdf", tc.resumeText(), tc.jobDescription(), tc.company(), tc.role(), 0.0
            );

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
            for (String s : actRes) {
                if (expRes.contains(s)) {
                    resTp++;
                } else {
                    resFp++;
                    findings.add(new AdversarialFinding(tc.id(), tc.scenario(), "CONTEXT_OWNERSHIP_FAILURE",
                            "False positive resume skill: " + s));
                }
            }
            for (String s : expRes) {
                if (!actRes.contains(s)) {
                    resFn++;
                    findings.add(new AdversarialFinding(tc.id(), tc.scenario(), "EXTRACTION_FAILURE",
                            "False negative resume skill: " + s));
                }
            }

            Map<String, String> actReqs = new LinkedHashMap<>();
            if (first.getRequirementAnalysis() != null) {
                addDtos(actReqs, first.getRequirementAnalysis().experience());
                addDtos(actReqs, first.getRequirementAnalysis().education());
                addDtos(actReqs, first.getRequirementAnalysis().certifications());
            }

            for (ExpectedRequirement er : tc.expectedRequirements()) {
                String key = er.category() + "|" + er.label() + "|" + er.level();
                String act = actReqs.get(key);
                boolean matched = er.status().equals(act);
                switch (er.category()) {
                    case "EXPERIENCE" -> { expTotal++; if (matched) expOk++; }
                    case "CERTIFICATION" -> { certTotal++; if (matched) certOk++; }
                    case "EDUCATION" -> { eduTotal++; if (matched) eduOk++; }
                    default -> { }
                }
                if (act != null) {
                    confusion.get(er.status()).merge(act, 1, Integer::sum);
                    if (!matched) {
                        findings.add(new AdversarialFinding(tc.id(), tc.scenario(), "CLASSIFICATION_FAILURE",
                                key + ": expected " + er.status() + " got " + act));
                    }
                } else {
                    findings.add(new AdversarialFinding(tc.id(), tc.scenario(), "EXTRACTION_FAILURE",
                            "Missing requirement extraction: " + key));
                }
            }
        }

        return new AdversarialReport(
                dataset.datasetVersion(), dataset.annotationVersion(),
                SkillCatalog.CATALOG_VERSION, SkillCatalog.CANONICAL_SKILLS.size(),
                SkillCatalog.SKILL_ALIASES.size(), RoleCatalog.ROLE_SKILLS.size(),
                dataset.cases().size(),
                computePrf(resTp, resFp, resFn),
                expOk, expTotal, certOk, certTotal, eduOk, eduTotal,
                confusion, atsFormulaOk, atsDetOk, atsBoundsOk, findings
        );
    }

    public void writeJsonReport(AdversarialReport report, Path outputPath) throws IOException {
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
