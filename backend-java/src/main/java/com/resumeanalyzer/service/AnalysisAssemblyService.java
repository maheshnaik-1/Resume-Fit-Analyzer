package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.RoleCatalog;
import com.resumeanalyzer.dto.AnalysisResponseDto;
import com.resumeanalyzer.dto.AtsCalculationResultDto;
import com.resumeanalyzer.dto.BestResumeDto;
import com.resumeanalyzer.dto.RequirementAnalysisDto;
import com.resumeanalyzer.dto.RequirementComparisonDto;
import com.resumeanalyzer.dto.ResumeImprovementDto;
import com.resumeanalyzer.dto.ResumeSummaryDto;
import com.resumeanalyzer.dto.RoleMatchDto;
import com.resumeanalyzer.dto.ScoreBreakdownDto;
import com.resumeanalyzer.dto.SkillAnalysisResultDto;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import com.resumeanalyzer.service.evidence.SkillEvidenceSummaryMapper;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;
import com.resumeanalyzer.service.requirements.JobRequirementProfile;
import com.resumeanalyzer.service.requirements.RequirementComparisonItem;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
public class AnalysisAssemblyService {

    private final ResumeSectionParserService sectionParserService;
    private final SkillEngineService skillEngineService;
    private final AtsScoringService atsScoringService;
    private final RoleMatchingService roleMatchingService;
    private final SuggestionService suggestionService;
    private final ResumeHealthService resumeHealthService;
    private final ResumeImprovementService resumeImprovementService;
    private final JobRequirementIntelligenceService requirementIntelligenceService;

    public AnalysisAssemblyService(
            ResumeSectionParserService sectionParserService,
            SkillEngineService skillEngineService,
            AtsScoringService atsScoringService,
            RoleMatchingService roleMatchingService,
            SuggestionService suggestionService,
            ResumeHealthService resumeHealthService,
            ResumeImprovementService resumeImprovementService
    ) {
        this(
                sectionParserService,
                skillEngineService,
                atsScoringService,
                roleMatchingService,
                suggestionService,
                resumeHealthService,
                resumeImprovementService,
                new JobRequirementIntelligenceService(sectionParserService)
        );
    }

    @Autowired
    public AnalysisAssemblyService(
            ResumeSectionParserService sectionParserService,
            SkillEngineService skillEngineService,
            AtsScoringService atsScoringService,
            RoleMatchingService roleMatchingService,
            SuggestionService suggestionService,
            ResumeHealthService resumeHealthService,
            ResumeImprovementService resumeImprovementService,
            JobRequirementIntelligenceService requirementIntelligenceService
    ) {
        this.sectionParserService = sectionParserService;
        this.skillEngineService = skillEngineService;
        this.atsScoringService = atsScoringService;
        this.roleMatchingService = roleMatchingService;
        this.suggestionService = suggestionService;
        this.resumeHealthService = resumeHealthService;
        this.resumeImprovementService = resumeImprovementService;
        this.requirementIntelligenceService = requirementIntelligenceService != null
                ? requirementIntelligenceService
                : new JobRequirementIntelligenceService(sectionParserService);
    }

    public AnalysisResponseDto assembleAnalysis(
            String filename,
            String resumeText,
            String jobDescription,
            String company,
            String role,
            double analysisTime,
            BestResumeDto bestResume,
            ResumeImprovementDto resumeImprovement
    ) {
        return assembleAnalysis(
                filename,
                resumeText,
                jobDescription,
                company,
                role,
                analysisTime,
                bestResume,
                resumeImprovement,
                false
        );
    }

    public AnalysisResponseDto assembleAnalysis(
            String filename,
            String resumeText,
            String jobDescription,
            String company,
            String role,
            double analysisTime,
            BestResumeDto bestResume,
            ResumeImprovementDto resumeImprovement,
            boolean includeEvidence
    ) {
        String cleanCompany = company != null ? company.trim() : "";
        String cleanRole = role != null ? role.trim() : "";
        String displayCompany = toTitleCase(cleanCompany);
        String text = resumeText != null ? resumeText : "";
        String jd = jobDescription != null ? jobDescription : "";

        // 1. Parse Resume Sections
        List<String> detectedEducation = sectionParserService.extractEducation(text);
        List<String> detectedCertifications = sectionParserService.extractCertifications(text);
        List<String> detectedProjects = sectionParserService.extractProjects(text);

        // 2. Skill Detection & Gap Matching
        SkillAnalysisResultDto skillResult = skillEngineService.analyze(text, jd);
        List<String> detectedSkills = skillResult.getDetectedSkills();
        List<String> jobSkills = skillResult.getJobSkills();
        List<String> matchedSkills = skillResult.getMatchedSkills();
        List<String> missingSkills = skillResult.getMissingSkills();

        // Fall back to RoleCatalog ONLY when the job description text itself is blank.
        // A non-blank JD with zero recognized skills must not silently substitute unrelated RoleCatalog skills.
        if (jd.isBlank() && !cleanRole.isEmpty()) {
            for (Map.Entry<String, List<String>> entry : RoleCatalog.ROLE_SKILLS.entrySet()) {
                if (entry.getKey().equalsIgnoreCase(cleanRole)) {
                    jobSkills = new ArrayList<>(entry.getValue());
                    matchedSkills = skillEngineService.calculateMatchedSkills(jobSkills, detectedSkills);
                    missingSkills = skillEngineService.calculateMissingSkills(jobSkills, detectedSkills);
                    break;
                }
            }
        }

        // 3. ATS Scoring & Score Breakdown
        AtsCalculationResultDto atsResult = atsScoringService.calculateAtsScore(
                matchedSkills,
                jobSkills,
                detectedProjects,
                detectedEducation,
                detectedCertifications
        );
        double atsScore = atsResult.getAtsScore();
        ScoreBreakdownDto scoreBreakdown = atsResult.getScoreBreakdown();

        // 4. Role Matching
        List<RoleMatchDto> topMatches = roleMatchingService.matchRoles(detectedSkills, 3);
        List<String> recommendedRoles = roleMatchingService.extractRecommendedRoles(topMatches);

        // 5. Suggestions
        List<String> suggestions = suggestionService.generateSuggestions(
                topMatches,
                missingSkills,
                atsScore,
                detectedProjects,
                detectedCertifications,
                cleanCompany,
                cleanRole
        );

        // 6. Resume Health Report
        List<String> resumeHealth = resumeHealthService.calculateResumeHealth(
                scoreBreakdown.getSkills(),
                scoreBreakdown.getProjects(),
                scoreBreakdown.getEducation(),
                scoreBreakdown.getCertifications()
        );

        // 7. Resume Summary Object
        ResumeSummaryDto resumeSummary = new ResumeSummaryDto(
                detectedEducation,
                detectedProjects,
                detectedCertifications,
                detectedSkills
        );

        // 8. Construct Final Response DTO
        AnalysisResponseDto response = new AnalysisResponseDto(
                filename != null ? filename : "",
                displayCompany,
                cleanRole,
                displayCompany,
                cleanRole,
                resumeSummary,
                jobSkills,
                matchedSkills,
                missingSkills,
                atsScore,
                scoreBreakdown,
                recommendedRoles,
                topMatches,
                analysisTime,
                resumeHealth,
                suggestions,
                bestResume,
                resumeImprovement
        );

        // 9. Non-skill job requirement comparisons (informational only; omitted when empty to preserve 18-key API contract)
        JobRequirementProfile reqProfile = requirementIntelligenceService.analyzeAndCompare(jd, text);
        if (reqProfile != null && !reqProfile.comparisonResults().isEmpty()) {
            response.setRequirementAnalysis(toRequirementAnalysisDto(reqProfile));
        }

        // 10. Optional, transient sanitized evidence summaries (executed ONLY when explicitly requested)
        if (includeEvidence) {
            SkillEvidenceLedger ledger = skillEngineService.extractEvidence(text);
            response.setSkillEvidence(SkillEvidenceSummaryMapper.toSummaries(ledger));
        }

        return response;
    }

    private RequirementAnalysisDto toRequirementAnalysisDto(JobRequirementProfile profile) {
        if (profile == null || profile.comparisonResults().isEmpty()) {
            return RequirementAnalysisDto.empty();
        }
        List<RequirementComparisonDto> experience = new ArrayList<>();
        List<RequirementComparisonDto> education = new ArrayList<>();
        List<RequirementComparisonDto> certifications = new ArrayList<>();

        for (RequirementComparisonItem item : profile.comparisonResults()) {
            RequirementComparisonDto dto = new RequirementComparisonDto(
                    item.category().name(),
                    item.requirementLabel(),
                    item.level().name(),
                    item.status().name(),
                    item.explanation(),
                    item.evidenceReferences()
            );
            switch (item.category()) {
                case EXPERIENCE -> experience.add(dto);
                case EDUCATION -> education.add(dto);
                case CERTIFICATION -> certifications.add(dto);
            }
        }
        return new RequirementAnalysisDto(experience, education, certifications);
    }

    public AnalysisResponseDto assembleAnalysis(
            String filename,
            String resumeText,
            String jobDescription,
            String company,
            String role,
            double analysisTime
    ) {
        return assembleAnalysis(filename, resumeText, jobDescription, company, role, analysisTime, null, null);
    }

    private String toTitleCase(String input) {
        if (input == null || input.isEmpty()) {
            return "";
        }
        String[] words = input.split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (!word.isEmpty()) {
                sb.append(Character.toUpperCase(word.charAt(0)));
                if (word.length() > 1) {
                    sb.append(word.substring(1).toLowerCase());
                }
            }
            if (i < words.length - 1) {
                sb.append(" ");
            }
        }
        return sb.toString();
    }
}
